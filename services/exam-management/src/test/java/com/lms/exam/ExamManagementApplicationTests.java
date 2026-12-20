package com.lms.exam;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.CandidateEligibilityVerifier;
import com.lms.exam.service.PaperService;
import com.lms.exam.service.QuestionPublicationVerifier;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.time.Duration;
import java.util.Properties;
import java.util.Collections;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.kafka.KafkaContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.serialization.StringDeserializer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers
@SpringBootTest
@AutoConfigureMockMvc
@Import(ExamManagementApplicationTests.TestSupport.class)
class ExamManagementApplicationTests {

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine")
            .withDatabaseName("exam_db")
            .withUsername("exam_test")
            .withPassword("exam_test");

    @Container
    static final KafkaContainer kafka = new KafkaContainer("apache/kafka:4.1.1");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private PaperService paperService;

    @TestConfiguration(proxyBeanMethods = false)
    static class TestSupport {
        @Bean
        @Primary
        QuestionPublicationVerifier testQuestionPublicationVerifier() {
            return questionVersionId -> true;
        }

        @Bean
        @Primary
        CandidateEligibilityVerifier testCandidateEligibilityVerifier() {
            return candidateId -> true;
        }
    }

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.datasource.hikari.connection-init-sql",
                () -> "SET search_path TO exam_management");
        registry.add("spring.flyway.schemas", () -> "exam_management");
        registry.add("spring.flyway.default-schema", () -> "exam_management");
        registry.add("spring.jpa.properties.hibernate.default_schema", () -> "exam_management");
        registry.add("spring.kafka.bootstrap-servers", kafka::getBootstrapServers);
    }

    @Test
    void flywayCreatesRequiredTablesAndConstraints() {
        assertThat(jdbcTemplate.queryForObject(
                "SELECT to_regclass('exam_management.exam_categories') IS NOT NULL", Boolean.class)).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT to_regclass('exam_management.outbox_events') IS NOT NULL", Boolean.class)).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_constraint WHERE conname = 'ex_exam_schedules_no_overlap'",
                Integer.class)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM pg_trigger WHERE tgname = 'trg_exam_paper_items_snapshot_immutable'",
                Integer.class)).isEqualTo(1);
    }

    @Test
    void databaseRejectsNonPositiveExamDuration() {
        UUID categoryId = insertCategory();
        UUID organisationId = UUID.randomUUID();
        UUID creatorId = UUID.randomUUID();

        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO examinations (
                    organisation_id, exam_code, exam_name, category_id, exam_type,
                    exam_mode, duration_minutes, created_by
                ) VALUES (?, ?, 'Invalid Duration', ?, 'OBJECTIVE', 'ONLINE', 0, ?)
                """, organisationId, UUID.randomUUID().toString(), categoryId, creatorId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void databaseEnforcesOrganisationScopedExamCodeUniqueness() {
        UUID categoryId = insertCategory();
        UUID organisationId = UUID.randomUUID();
        String code = "DUP-" + UUID.randomUUID();
        UUID creatorId = UUID.randomUUID();
        insertExam(organisationId, code, categoryId, creatorId);

        assertThatThrownBy(() -> insertExam(organisationId, code, categoryId, creatorId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void publicationCommitsSnapshotAuditAndOutboxTogether() {
        UUID categoryId = insertCategory();
        UUID organisationId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID examId = insertExam(organisationId, "PUB-" + UUID.randomUUID(), categoryId, actorId);
        jdbcTemplate.update("UPDATE examinations SET status = 'APPROVED', approved_by = ? WHERE id = ?",
                actorId, examId);
        jdbcTemplate.update("INSERT INTO exam_settings (exam_id) VALUES (?)", examId);
        UUID sectionId = jdbcTemplate.queryForObject("""
                INSERT INTO exam_sections (exam_id, section_name, sequence_no)
                VALUES (?, 'Core Java', 1)
                RETURNING id
                """, UUID.class, examId);
        Instant start = Instant.now().plusSeconds(3600);
        jdbcTemplate.update(
                "INSERT INTO exam_schedules (exam_id, start_time, end_time) VALUES (?, ?, ?)",
                examId, Timestamp.from(start), Timestamp.from(start.plusSeconds(5400)));
        UUID snapshotId = jdbcTemplate.queryForObject("""
                INSERT INTO exam_paper_snapshots (exam_id, version_no, content_hash, created_by)
                VALUES (?, 1, 'pending', ?)
                RETURNING id
                """, UUID.class, examId, actorId);
        jdbcTemplate.update("""
                INSERT INTO exam_paper_items (
                    snapshot_id, exam_id, section_id, question_version_id,
                    question_sequence, marks
                ) VALUES (?, ?, ?, ?, 1, 50)
                """, snapshotId, examId, sectionId, UUID.randomUUID());
        UUID correlationId = UUID.randomUUID();

        var published = paperService.publish(organisationId, examId, actorId, correlationId);

        assertThat(published.getId()).isEqualTo(snapshotId);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM examinations WHERE id = ?", String.class, examId)).isEqualTo("PUBLISHED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM exam_paper_snapshots WHERE id = ?", String.class, snapshotId))
                .isEqualTo("PUBLISHED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM exam_status_history WHERE exam_id = ? AND new_status = 'PUBLISHED'",
                Integer.class, examId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM exam_audit_logs WHERE exam_id = ? AND action = 'EXAM_PUBLISHED'",
                Integer.class, examId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'exam.published.v1'",
                Integer.class, examId)).isEqualTo(1);
    }

    @Test
    void invalidPublicationDoesNotChangeExamOrCreateOutboxEvent() {
        UUID categoryId = insertCategory();
        UUID organisationId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID examId = insertExam(organisationId, "BAD-" + UUID.randomUUID(), categoryId, actorId);
        jdbcTemplate.update("""
                UPDATE examinations SET status = 'APPROVED', approved_by = ?, passing_marks = 100 WHERE id = ?
                """, actorId, examId);
        jdbcTemplate.update("INSERT INTO exam_settings (exam_id) VALUES (?)", examId);
        UUID sectionId = jdbcTemplate.queryForObject("""
                INSERT INTO exam_sections (exam_id, section_name, sequence_no)
                VALUES (?, 'Core Java', 1) RETURNING id
                """, UUID.class, examId);
        Instant start = Instant.now().plusSeconds(3600);
        jdbcTemplate.update(
                "INSERT INTO exam_schedules (exam_id, start_time, end_time) VALUES (?, ?, ?)",
                examId, Timestamp.from(start), Timestamp.from(start.plusSeconds(5400)));
        UUID snapshotId = jdbcTemplate.queryForObject("""
                INSERT INTO exam_paper_snapshots (exam_id, version_no, content_hash, created_by)
                VALUES (?, 1, 'pending', ?) RETURNING id
                """, UUID.class, examId, actorId);
        jdbcTemplate.update("""
                INSERT INTO exam_paper_items (
                    snapshot_id, exam_id, section_id, question_version_id,
                    question_sequence, marks
                ) VALUES (?, ?, ?, ?, 1, 50)
                """, snapshotId, examId, sectionId, UUID.randomUUID());

        assertThatThrownBy(() -> paperService.publish(
                organisationId, examId, actorId, UUID.randomUUID()))
                .isInstanceOf(ApiException.class);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT status FROM examinations WHERE id = ?", String.class, examId)).isEqualTo("APPROVED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ?", Integer.class, examId)).isZero();
    }

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/exams"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void candidateRoleCannotAccessAdministrativeExamListing() throws Exception {
        mockMvc.perform(get("/api/v1/exams").with(jwt()
                        .jwt(token -> token.claim("sub", UUID.randomUUID().toString())
                                .claim("organisation_id", UUID.randomUUID().toString())
                                .claim("aud", List.of("examination-service")))
                        .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                                "ROLE_CANDIDATE"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentCanOnlyReadOwnAssignedPublishedExamsWithoutQuestionAnswers() throws Exception {
        UUID candidateId = UUID.randomUUID();
        UUID organisationId = UUID.randomUUID();
        UUID examId = createPublishedExamWithAssignment(candidateId, organisationId);
        createPublishedExamWithAssignment(UUID.randomUUID(), organisationId);

        mockMvc.perform(get("/api/v1/candidate/exams")
                        .with(jwt().jwt(token -> token
                                .subject(candidateId.toString())
                                .claim("aud", List.of("examination-service"))
                                .claim("realm_access", Map.of("roles", List.of("STUDENT"))))
                        .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                                "ROLE_CANDIDATE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isArray())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].examId").value(examId.toString()))
                .andExpect(jsonPath("$[0].name").value("Candidate Accessible Exam"))
                .andExpect(jsonPath("$[0].schedules[0].timeZone").value("UTC"))
                .andExpect(jsonPath("$[0].correctAnswers").doesNotExist())
                .andExpect(jsonPath("$[0].answerKey").doesNotExist());

        mockMvc.perform(get("/api/v1/exams")
                        .with(jwt().jwt(token -> token
                                .subject(candidateId.toString())
                                .claim("aud", List.of("examination-service"))
                                .claim("realm_access", Map.of("roles", List.of("STUDENT"))))
                        .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                                "ROLE_CANDIDATE"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void candidateEndpointRejectsNonCandidateRoles() throws Exception {
        mockMvc.perform(get("/api/v1/candidate/exams").with(jwt()
                        .jwt(token -> token.subject(UUID.randomUUID().toString())
                                .claim("aud", List.of("examination-service")))
                        .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                                "ROLE_ADMIN"))))
                .andExpect(status().isForbidden());
    }

    @Test
    void examinationManagementFlowWorksThroughRestApi() throws Exception {
        UUID organisationId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        RequestPostProcessor admin = adminToken(actorId, organisationId);

        JsonNode category = responseBody(mockMvc.perform(post("/api/v1/exam-categories")
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"FLOW-%s","name":"Flow Category"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String categoryId = category.get("id").asText();

        JsonNode exam = responseBody(mockMvc.perform(post("/api/v1/exams")
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code":"FLOW-%s",
                                  "name":"API Flow Examination",
                                  "categoryId":"%s",
                                  "type":"OBJECTIVE",
                                  "mode":"ONLINE",
                                  "durationMinutes":60,
                                  "passingMarks":5,
                                  "passingPercentage":50,
                                  "instructions":"<p>Read the questions.</p>"
                                }
                                """.formatted(UUID.randomUUID(), categoryId)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String examId = exam.get("id").asText();

        mockMvc.perform(get("/api/v1/exams/{examId}", examId).with(admin))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/exams").with(admin).param("status", "DRAFT"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.page.totalElements").exists());
        mockMvc.perform(get("/api/v1/exam-categories").with(admin))
                .andExpect(status().isOk());

        exam = responseBody(mockMvc.perform(put("/api/v1/exams/{examId}", examId)
                        .with(admin)
                        .header("If-Match", exam.get("version").asText())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code":"FLOW-UPDATED-%s",
                                  "name":"Updated API Flow Examination",
                                  "categoryId":"%s",
                                  "type":"OBJECTIVE",
                                  "mode":"ONLINE",
                                  "durationMinutes":60,
                                  "passingMarks":5,
                                  "passingPercentage":50,
                                  "instructions":"<p>Read the questions.</p>"
                                }
                                """.formatted(UUID.randomUUID(), categoryId)))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());

        JsonNode section = responseBody(mockMvc.perform(post("/api/v1/exams/{examId}/sections", examId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Core Java","sequence":1,"negativeMarking":false}
                                """))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String sectionId = section.get("id").asText();
        mockMvc.perform(put("/api/v1/exams/{examId}/sections/{sectionId}", examId, sectionId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name":"Core Java Updated","sequence":1,"negativeMarking":false}
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/exams/{examId}/sections", examId).with(admin))
                .andExpect(status().isOk());

        mockMvc.perform(put("/api/v1/exams/{examId}/settings", examId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "shuffleQuestions":false,
                                  "shuffleOptions":false,
                                  "negativeMarking":false,
                                  "allowBackNavigation":true,
                                  "allowMarkForReview":true,
                                  "autoSubmit":true,
                                  "maxAttempts":1,
                                  "webcamRequired":false,
                                  "screenSharingRequired":false,
                                  "tabChangeMonitoring":false,
                                  "resultVisibility":"AFTER_PUBLICATION",
                                  "lateEntryPolicy":"DENY",
                                  "lateEntryGraceMinutes":0,
                                  "sessionRecoveryPolicy":"RESUME"
                                }
                                """))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/exams/{examId}/settings", examId).with(admin))
                .andExpect(status().isOk());

        Instant startTime = Instant.now().plusSeconds(86_400);
        JsonNode schedule = responseBody(mockMvc.perform(post("/api/v1/exams/{examId}/schedules", examId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "startTime":"%s",
                                  "endTime":"%s",
                                  "timeZone":"UTC",
                                  "lateEntryAllowed":false
                                }
                                """.formatted(startTime, startTime.plusSeconds(3600))))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String scheduleId = schedule.get("id").asText();
        mockMvc.perform(put("/api/v1/exams/{examId}/schedules/{scheduleId}", examId, scheduleId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "startTime":"%s",
                                  "endTime":"%s",
                                  "timeZone":"UTC",
                                  "lateEntryAllowed":false
                                }
                                """.formatted(startTime.plusSeconds(60), startTime.plusSeconds(3660))))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/exams/{examId}/schedules", examId).with(admin))
                .andExpect(status().isOk());

        JsonNode snapshot = responseBody(mockMvc.perform(post("/api/v1/exams/{examId}/paper/snapshots", examId)
                        .with(admin))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String snapshotId = snapshot.get("id").asText();
        mockMvc.perform(post("/api/v1/exams/{examId}/paper/snapshots/{snapshotId}/items", examId, snapshotId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sectionId":"%s",
                                  "questionVersionId":"%s",
                                  "sequence":1,
                                  "difficulty":"EASY",
                                  "questionType":"MCQ",
                                  "marks":10,
                                  "negativeMarks":0
                                }
                                """.formatted(sectionId, UUID.randomUUID())))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/v1/exams/{examId}/paper/snapshots/{snapshotId}/preview",
                        examId, snapshotId).with(admin))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/exams/{examId}/submit-review", examId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Ready for approval\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/exams/{examId}/approve", examId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Approved\"}"))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/exams/{examId}/assignments", examId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"candidateId":"%s","maxAttempts":1}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/v1/exams/{examId}/assignments", examId).with(admin))
                .andExpect(status().isOk());

        JsonNode publishedPaper = responseBody(mockMvc.perform(post("/api/v1/exams/{examId}/publish", examId)
                        .with(admin)
                        .header("X-Correlation-ID", UUID.randomUUID().toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(publishedPaper.get("status").asText()).isEqualTo("PUBLISHED");
        JsonNode publishedExam = responseBody(mockMvc.perform(get("/api/v1/exams/{examId}", examId).with(admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(publishedExam.get("status").asText()).isEqualTo("PUBLISHED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'exam.published.v1'",
                Integer.class, UUID.fromString(examId))).isEqualTo(1);

        JsonNode closedExam = responseBody(mockMvc.perform(post("/api/v1/exams/{examId}/close", examId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Exam completed\"}"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(closedExam.get("status").asText()).isEqualTo("CLOSED");
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'exam.closed.v1'",
                Integer.class, UUID.fromString(examId))).isEqualTo(1);
    }

    @Test
    void outboxPublisherDeliversEventToKafkaAndMarksItPublished() throws Exception {
        UUID eventId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();
        String topic = "exam.integration.test.v1";
        String payload = """
                {"eventId":"%s","eventType":"EXAM_INTEGRATION_TEST","version":1,"aggregateId":"%s","occurredAt":"%s","correlationId":"%s","payload":{}}
                """.formatted(eventId, examId, Instant.now(), correlationId);
        jdbcTemplate.update("""
                INSERT INTO outbox_events (id, aggregate_id, event_type, payload, correlation_id)
                VALUES (?, ?, ?, ?::jsonb, ?)
                """, eventId, examId, topic, payload, correlationId);

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() ->
                assertThat(jdbcTemplate.queryForObject(
                        "SELECT event_status FROM outbox_events WHERE id = ?", String.class, eventId))
                        .isEqualTo("PUBLISHED"));

        Properties properties = new Properties();
        properties.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, kafka.getBootstrapServers());
        properties.put(ConsumerConfig.GROUP_ID_CONFIG, "exam-test-" + UUID.randomUUID());
        properties.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, "earliest");
        properties.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        properties.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class.getName());
        try (KafkaConsumer<String, String> consumer = new KafkaConsumer<>(properties)) {
            consumer.subscribe(Collections.singleton(topic));
            await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
                var records = consumer.poll(Duration.ofMillis(500));
                assertThat(records).anySatisfy(record -> {
                    assertThat(record.key()).isEqualTo(examId.toString());
                    assertThat(record.value()).contains(eventId.toString());
                });
            });
        }
    }

    private RequestPostProcessor adminToken(UUID actorId, UUID organisationId) {
        return jwt().jwt(token -> token
                        .claim("sub", actorId.toString())
                        .claim("organisation_id", organisationId.toString())
                        .claim("aud", List.of("examination-service")))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                        "ROLE_ADMIN"));
    }

    private JsonNode responseBody(String body) throws Exception {
        return objectMapper.readTree(body);
    }

    @Test
    void databaseRejectsOverlappingActiveSchedulesForOneExam() {
        UUID examId = insertDraftExam();
        Instant start = Instant.parse("2026-01-01T10:00:00Z");
        jdbcTemplate.update(
                "INSERT INTO exam_schedules (exam_id, start_time, end_time) VALUES (?, ?, ?)",
                examId, Timestamp.from(start), Timestamp.from(start.plusSeconds(3600)));

        assertThatThrownBy(() -> jdbcTemplate.update(
                "INSERT INTO exam_schedules (exam_id, start_time, end_time) VALUES (?, ?, ?)",
                examId, Timestamp.from(start.plusSeconds(1800)), Timestamp.from(start.plusSeconds(5400))))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void publishedPaperAndExamContentAreImmutable() {
        UUID examId = insertDraftExam();
        UUID sectionId = jdbcTemplate.queryForObject("""
                INSERT INTO exam_sections (exam_id, section_name, sequence_no)
                VALUES (?, 'Core Java', 1)
                RETURNING id
                """, UUID.class, examId);
        UUID snapshotId = jdbcTemplate.queryForObject("""
                INSERT INTO exam_paper_snapshots (exam_id, version_no, content_hash, created_by)
                VALUES (?, 1, 'sha256:example', ?)
                RETURNING id
                """, UUID.class, examId, UUID.randomUUID());
        jdbcTemplate.update("""
                INSERT INTO exam_paper_items (
                    snapshot_id, exam_id, section_id, question_version_id,
                    question_sequence, marks
                ) VALUES (?, ?, ?, ?, 1, 5)
                """, snapshotId, examId, sectionId, UUID.randomUUID());
        jdbcTemplate.update(
                "UPDATE exam_paper_snapshots SET status = 'PUBLISHED', published_at = CURRENT_TIMESTAMP WHERE id = ?",
                snapshotId);
        jdbcTemplate.update("""
                UPDATE examinations
                SET status = 'PUBLISHED', published_at = CURRENT_TIMESTAMP,
                    published_by = ?, published_paper_snapshot_id = ?
                WHERE id = ?
                """, UUID.randomUUID(), snapshotId, examId);

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE exam_paper_items SET marks = 10 WHERE snapshot_id = ?", snapshotId))
                .isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE examinations SET exam_name = 'Changed after publication' WHERE id = ?", examId))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    private UUID insertCategory() {
        String code = "CAT-" + UUID.randomUUID();
        return jdbcTemplate.queryForObject("""
                INSERT INTO exam_categories (category_code, category_name)
                VALUES (?, 'Test Category')
                RETURNING id
                """, UUID.class, code);
    }

    private UUID insertDraftExam() {
        UUID categoryId = insertCategory();
        return insertExam(UUID.randomUUID(), "EX-" + UUID.randomUUID(), categoryId, UUID.randomUUID());
    }

    private UUID createPublishedExamWithAssignment(UUID candidateId, UUID organisationId) {
        UUID categoryId = insertCategory();
        UUID creatorId = UUID.randomUUID();
        UUID examId = jdbcTemplate.queryForObject("""
                INSERT INTO examinations (
                    organisation_id, exam_code, exam_name, description, category_id,
                    exam_type, exam_mode, duration_minutes, passing_marks, instructions, created_by
                ) VALUES (?, ?, 'Candidate Accessible Exam', 'Safe candidate details',
                          ?, 'OBJECTIVE', 'ONLINE', 45, 10, 'Read all instructions', ?)
                RETURNING id
                """, UUID.class, organisationId, "CAND-" + UUID.randomUUID(), categoryId, creatorId);
        UUID snapshotId = jdbcTemplate.queryForObject("""
                INSERT INTO exam_paper_snapshots (exam_id, version_no, content_hash, created_by)
                VALUES (?, 1, 'sha256:test', ?) RETURNING id
                """, UUID.class, examId, creatorId);
        jdbcTemplate.update("""
                UPDATE examinations SET status = 'PUBLISHED', published_by = ?,
                    published_at = CURRENT_TIMESTAMP, published_paper_snapshot_id = ?
                WHERE id = ?
                """, creatorId, snapshotId, examId);
        jdbcTemplate.update("""
                INSERT INTO exam_assignments (exam_id, candidate_id, max_attempts, assigned_by)
                VALUES (?, ?, 2, ?)
                """, examId, candidateId, creatorId);
        Instant start = Instant.now().plusSeconds(86_400);
        jdbcTemplate.update("""
                INSERT INTO exam_schedules (exam_id, start_time, end_time, time_zone, late_entry_allowed)
                VALUES (?, ?, ?, 'UTC', TRUE)
                """, examId, Timestamp.from(start), Timestamp.from(start.plusSeconds(3600)));
        return examId;
    }

    private UUID insertExam(UUID organisationId, String code, UUID categoryId, UUID creatorId) {
        return jdbcTemplate.queryForObject("""
                INSERT INTO examinations (
                    organisation_id, exam_code, exam_name, category_id, exam_type,
                    exam_mode, duration_minutes, created_by
                ) VALUES (?, ?, 'Test Exam', ?, 'OBJECTIVE', 'ONLINE', 60, ?)
                RETURNING id
                """, UUID.class, organisationId, code, categoryId, creatorId);
    }
}
