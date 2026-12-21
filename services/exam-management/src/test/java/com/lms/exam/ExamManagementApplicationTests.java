package com.lms.exam;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.CandidateEligibilityVerifier;
import com.lms.exam.service.CandidateAttemptService;
import com.lms.exam.service.CandidateGroupMemberProvider;
import com.lms.exam.service.CandidateQuestionContentProvider;
import com.lms.exam.service.PaperService;
import com.lms.exam.service.QuestionPublicationVerifier;
import com.lms.exam.service.QuestionBankQuestionProvider;
import com.lms.exam.service.QuestionGrader;
import com.lms.exam.domain.QuestionDifficulty;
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
import java.math.BigDecimal;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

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
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.transaction.support.TransactionTemplate;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Testcontainers
@SpringBootTest
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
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

    @Autowired
    private CandidateAttemptService candidateAttemptService;

    @Autowired
    private TransactionTemplate transactions;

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
            return (candidateId, accessToken) -> true;
        }

        @Bean
        @Primary
        CandidateGroupMemberProvider testCandidateGroupMemberProvider() {
            return (groupId, accessToken) -> List.of(UUID.randomUUID());
        }

        @Bean
        @Primary
        CandidateQuestionContentProvider testCandidateQuestionContentProvider() {
            return (questionVersionId, accessToken) -> {
                var content = tools.jackson.databind.node.JsonNodeFactory.instance.objectNode()
                        .put("text", "Which language runs on the JVM?")
                        .put("answerKey", "Java");
                var options = tools.jackson.databind.node.JsonNodeFactory.instance.arrayNode()
                        .add(tools.jackson.databind.node.JsonNodeFactory.instance.objectNode()
                                .put("id", "option-1").put("text", "Java").put("isCorrect", true))
                        .add(tools.jackson.databind.node.JsonNodeFactory.instance.objectNode()
                                .put("id", "option-2").put("text", "Ruby").put("isCorrect", false));
                return new CandidateQuestionContentProvider.CandidateQuestion(
                        questionVersionId, "SINGLE_CHOICE", content, options);
            };
        }

        @Bean
        @Primary
        QuestionBankQuestionProvider testQuestionBankQuestionProvider() {
            return (filter, accessToken) -> java.util.stream.IntStream.range(0, filter.size())
                    .mapToObj(index -> new QuestionBankQuestionProvider.Question(
                            UUID.nameUUIDFromBytes(("test-question-" + index).getBytes()),
                            filter.difficulty() == null ? QuestionDifficulty.MEDIUM : filter.difficulty(),
                            filter.questionType() == null ? "MCQ" : filter.questionType()))
                    .toList();
        }

        @Bean
        @Primary
        QuestionGrader testQuestionGrader() {
            return (examId, candidateId, attemptId, answers, accessToken) -> answers.stream()
                    .map(answer -> new QuestionGrader.GradeResult(
                            answer.questionVersionId(), BigDecimal.ONE.min(answer.marks())))
                    .toList();
        }
    }

    @DynamicPropertySource
    static void configureDatabase(DynamicPropertyRegistry registry) {
        registry.add("app.jwt.secret", () -> "test-only-jwt-secret-with-at-least-32-characters");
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
                "SELECT to_regclass('exam_management.exam_attempts') IS NOT NULL", Boolean.class)).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT to_regclass('exam_management.exam_proctor_events') IS NOT NULL", Boolean.class)).isTrue();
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
    void expiredAutoSubmissionPersistsPendingBeforeGrading() {
        UUID actorId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID examId = insertExam(UUID.randomUUID(), "AUTO-" + UUID.randomUUID(), insertCategory(), actorId);
        jdbcTemplate.update("INSERT INTO exam_settings (exam_id, auto_submit) VALUES (?, true)", examId);
        UUID sectionId = jdbcTemplate.queryForObject("""
                INSERT INTO exam_sections (exam_id, section_name, sequence_no)
                VALUES (?, 'Core', 1) RETURNING id
                """, UUID.class, examId);
        UUID snapshotId = jdbcTemplate.queryForObject("""
                INSERT INTO exam_paper_snapshots (exam_id, version_no, content_hash, created_by)
                VALUES (?, 1, 'pending', ?) RETURNING id
                """, UUID.class, examId, actorId);
        UUID questionId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO exam_paper_items (snapshot_id, exam_id, section_id, question_version_id,
                    question_sequence, marks) VALUES (?, ?, ?, ?, 1, 10)
                """, snapshotId, examId, sectionId, questionId);
        jdbcTemplate.update("""
                UPDATE exam_paper_snapshots SET status = 'PUBLISHED', published_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """, snapshotId);
        jdbcTemplate.update("""
                UPDATE examinations SET status = 'PUBLISHED', published_by = ?,
                    published_at = CURRENT_TIMESTAMP, published_paper_snapshot_id = ? WHERE id = ?
                """, actorId, snapshotId, examId);
        UUID assignmentId = jdbcTemplate.queryForObject("""
                INSERT INTO exam_assignments (exam_id, candidate_id, assigned_by)
                VALUES (?, ?, ?) RETURNING id
                """, UUID.class, examId, candidateId, actorId);
        UUID attemptId = jdbcTemplate.queryForObject("""
                INSERT INTO exam_attempts (assignment_id, exam_id, paper_snapshot_id, candidate_id, attempt_number,
                    answers, maximum_score, started_at, deadline_at)
                VALUES (?, ?, ?, ?, 1, jsonb_build_object(CAST(? AS text), 'answer'), 10,
                    CURRENT_TIMESTAMP - INTERVAL '2 minutes', CURRENT_TIMESTAMP - INTERVAL '1 minute')
                RETURNING id
                """, UUID.class, assignmentId, examId, snapshotId, candidateId, questionId.toString());

        assertThat(candidateAttemptService.finalizeExpired(attemptId)).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT grading_status FROM exam_attempts WHERE id = ?", String.class, attemptId))
                .isEqualTo("PENDING");
        assertThat(candidateAttemptService.gradePending(attemptId, "service-token")).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT grading_status FROM exam_attempts WHERE id = ?", String.class, attemptId))
                .isEqualTo("COMPLETE");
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
    void publicationRejectsOnlyExpiredSchedules() {
        UUID categoryId = insertCategory();
        UUID organisationId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID examId = insertExam(organisationId, "EXP-" + UUID.randomUUID(), categoryId, actorId);
        jdbcTemplate.update("UPDATE examinations SET status = 'APPROVED', approved_by = ? WHERE id = ?",
                actorId, examId);
        jdbcTemplate.update("INSERT INTO exam_settings (exam_id) VALUES (?)", examId);
        UUID sectionId = jdbcTemplate.queryForObject("""
                INSERT INTO exam_sections (exam_id, section_name, sequence_no)
                VALUES (?, 'Core Java', 1) RETURNING id
                """, UUID.class, examId);
        Instant end = Instant.now().minusSeconds(3600);
        jdbcTemplate.update(
                "INSERT INTO exam_schedules (exam_id, start_time, end_time) VALUES (?, ?, ?)",
                examId, Timestamp.from(end.minusSeconds(3600)), Timestamp.from(end));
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
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("schedule");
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

        var candidate = jwt().jwt(token -> token
                        .subject(candidateId.toString())
                        .claim("aud", List.of("examination-service"))
                        .claim("realm_access", Map.of("roles", List.of("STUDENT"))))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                        "ROLE_CANDIDATE"));
        mockMvc.perform(get("/api/v1/candidate/exams/{examId}/paper", examId).with(candidate))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/candidate/exams/{examId}/attempts", examId).with(candidate))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/candidate/exams/{examId}/paper", examId)
                        .with(jwt().jwt(token -> token
                                .subject(candidateId.toString())
                                .claim("aud", List.of("examination-service"))
                                .claim("realm_access", Map.of("roles", List.of("STUDENT"))))
                        .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                                "ROLE_CANDIDATE"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sections[0].questions[0].content.text")
                        .value("Which language runs on the JVM?"))
                .andExpect(jsonPath("$.sections[0].questions[0].options[0].text").value("Java"))
                .andExpect(jsonPath("$.sections[0].questions[0].options[0].isCorrect").doesNotExist())
                .andExpect(jsonPath("$.sections[0].questions[0].content.answerKey").doesNotExist());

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
    void shuffledPaperIsStableForAnActiveAttemptAndUnavailableAfterSubmission() throws Exception {
        UUID candidateId = UUID.randomUUID();
        UUID examId = createPublishedExamWithAssignment(candidateId, UUID.randomUUID(), true);
        var candidate = jwt().jwt(token -> token.subject(candidateId.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        JsonNode attempt = responseBody(mockMvc.perform(
                        post("/api/v1/candidate/exams/{examId}/attempts", examId).with(candidate))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String first = mockMvc.perform(get("/api/v1/candidate/exams/{examId}/paper", examId).with(candidate))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        String second = mockMvc.perform(get("/api/v1/candidate/exams/{examId}/paper", examId).with(candidate))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertThat(responseBody(first)).isEqualTo(responseBody(second));
        assertThat(responseBody(first).get("sections").get(0).get("questions").size()).isEqualTo(9);
        mockMvc.perform(post("/api/v1/candidate/exams/attempts/{attemptId}/submit",
                        attempt.get("attemptId").asText()).with(candidate))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/candidate/exams/{examId}/paper", examId).with(candidate))
                .andExpect(status().isConflict());
    }

    @Test
    void navigationAndReviewFollowShuffledPaperOrderAndExamSettings() throws Exception {
        UUID candidateId = UUID.randomUUID();
        UUID examId = createPublishedExamWithAssignment(candidateId, UUID.randomUUID(), true, false, true);
        var candidate = jwt().jwt(token -> token.subject(candidateId.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        JsonNode attempt = responseBody(mockMvc.perform(
                        post("/api/v1/candidate/exams/{examId}/attempts", examId).with(candidate))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String attemptId = attempt.get("attemptId").asText();
        JsonNode paper = responseBody(mockMvc.perform(
                        get("/api/v1/candidate/exams/{examId}/paper", examId).with(candidate))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String first = paper.get("sections").get(0).get("questions").get(0).get("questionVersionId").asText();
        String second = paper.get("sections").get(0).get("questions").get(1).get("questionVersionId").asText();
        String nav = "/api/v1/candidate/exams/attempts/{attemptId}/questions/{questionId}/navigation";
        String review = "/api/v1/candidate/exams/attempts/{attemptId}/questions/{questionId}/review";
        String answers = "/api/v1/candidate/exams/attempts/{attemptId}/answers/{questionId}";

        mockMvc.perform(put(answers, attemptId, first).with(candidate)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"option-1\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(put(nav, attemptId, first).with(candidate))
                .andExpect(status().isOk()).andExpect(jsonPath("$.currentQuestionVersionId").value(first));
        mockMvc.perform(put(review, attemptId, first).with(candidate)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"marked\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.markedForReview[0]").value(first));
        mockMvc.perform(put(nav, attemptId, second).with(candidate)).andExpect(status().isOk());
        mockMvc.perform(put(nav, attemptId, first).with(candidate)).andExpect(status().isConflict());
        mockMvc.perform(put(answers, attemptId, first).with(candidate)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"option-1\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(put(answers, attemptId, second).with(candidate)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"option-1\"}"))
                .andExpect(status().isOk());
        var otherCandidate = jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        mockMvc.perform(put(nav, attemptId, second).with(otherCandidate)).andExpect(status().isNotFound());
    }

    @Test
    void paperRevisionKeepsExistingAttemptsOnTheirOriginalPaper() throws Exception {
        UUID organisationId = UUID.randomUUID();
        UUID firstCandidateId = UUID.randomUUID();
        UUID secondCandidateId = UUID.randomUUID();
        UUID examId = createPublishedExamWithAssignment(firstCandidateId, organisationId);
        UUID oldSnapshot = jdbcTemplate.queryForObject(
                "SELECT published_paper_snapshot_id FROM examinations WHERE id = ?", UUID.class, examId);
        UUID oldQuestion = jdbcTemplate.queryForObject(
                "SELECT question_version_id FROM exam_paper_items WHERE snapshot_id = ?", UUID.class, oldSnapshot);
        UUID section = jdbcTemplate.queryForObject(
                "SELECT section_id FROM exam_paper_items WHERE snapshot_id = ?", UUID.class, oldSnapshot);
        jdbcTemplate.update("""
                INSERT INTO exam_assignments (exam_id, candidate_id, assigned_by)
                VALUES (?, ?, ?)
                """, examId, secondCandidateId, UUID.randomUUID());
        var firstCandidate = jwt().jwt(token -> token.subject(firstCandidateId.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        var secondCandidate = jwt().jwt(token -> token.subject(secondCandidateId.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        var admin = adminToken(UUID.randomUUID(), organisationId);
        var examiner = jwt().jwt(token -> token.subject(UUID.randomUUID().toString())
                        .claim("organisation_id", organisationId.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_EXAMINER"));
        String oldAttempt = responseBody(mockMvc.perform(
                        post("/api/v1/candidate/exams/{examId}/attempts", examId).with(firstCandidate))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("attemptId").asText();
        JsonNode revision = responseBody(mockMvc.perform(post("/api/v1/exams/{examId}/paper/revisions", examId)
                        .with(admin))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        UUID revisionId = UUID.fromString(revision.get("id").asText());
        mockMvc.perform(post("/api/v1/exams/{examId}/paper/revisions/{snapshotId}/publish", examId, revisionId)
                        .with(examiner)).andExpect(status().isForbidden());
        JsonNode copiedItems = responseBody(mockMvc.perform(
                        get("/api/v1/exams/{examId}/paper/snapshots/{snapshotId}/preview", examId, revisionId)
                                .with(admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        mockMvc.perform(delete("/api/v1/exams/{examId}/paper/snapshots/{snapshotId}/items/{itemId}",
                        examId, revisionId, copiedItems.get(0).get("id").asText()).with(admin))
                .andExpect(status().isNoContent());
        mockMvc.perform(post("/api/v1/exams/{examId}/paper/revisions/{snapshotId}/publish", examId, revisionId)
                        .with(admin)).andExpect(status().isConflict());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT published_paper_snapshot_id FROM examinations WHERE id = ?", UUID.class, examId))
                .isEqualTo(oldSnapshot);
        UUID newQuestion = UUID.randomUUID();
        mockMvc.perform(post("/api/v1/exams/{examId}/paper/snapshots/{snapshotId}/items", examId, revisionId)
                        .with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sectionId":"%s","questionVersionId":"%s","sequence":1,"marks":20}
                                """.formatted(section, newQuestion)))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/exams/{examId}/paper/revisions/{snapshotId}/publish", examId, revisionId)
                        .with(admin)).andExpect(status().isOk());
        String newAttempt = responseBody(mockMvc.perform(
                        post("/api/v1/candidate/exams/{examId}/attempts", examId).with(secondCandidate))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("attemptId").asText();
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE exam_attempts SET paper_snapshot_id = ? WHERE id = ?",
                revisionId, UUID.fromString(oldAttempt))).isInstanceOf(DataIntegrityViolationException.class);
        jdbcTemplate.update("UPDATE exam_paper_snapshots SET status = 'RETIRED' WHERE id = ?", oldSnapshot);
        mockMvc.perform(get("/api/v1/candidate/exams/{examId}/paper", examId).with(firstCandidate))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.snapshotId").value(oldSnapshot.toString()))
                .andExpect(jsonPath("$.sections[0].questions[0].questionVersionId").value(oldQuestion.toString()));
        mockMvc.perform(get("/api/v1/candidate/exams/{examId}/paper", examId).with(secondCandidate))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.snapshotId").value(revisionId.toString()))
                .andExpect(jsonPath("$.sections[0].questions[0].questionVersionId").value(newQuestion.toString()));
        String answerPath = "/api/v1/candidate/exams/attempts/{attemptId}/answers/{questionId}";
        mockMvc.perform(put(answerPath, oldAttempt, newQuestion).with(firstCandidate)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"old\"}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put(answerPath, oldAttempt, oldQuestion).with(firstCandidate)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"old\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/candidate/exams/attempts/{attemptId}/questions/{questionId}/navigation",
                        oldAttempt, oldQuestion).with(firstCandidate))
                .andExpect(status().isOk());
        mockMvc.perform(put("/api/v1/candidate/exams/attempts/{attemptId}/questions/{questionId}/review",
                        oldAttempt, oldQuestion).with(firstCandidate).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"marked\":true}"))
                .andExpect(status().isOk());
        mockMvc.perform(put(answerPath, newAttempt, newQuestion).with(secondCandidate)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"new\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/candidate/exams/attempts/{attemptId}/submit", oldAttempt)
                        .with(firstCandidate)).andExpect(status().isOk());
        assertThat(jdbcTemplate.queryForObject("""
                SELECT count(*) FROM outbox_events WHERE aggregate_id = ? AND event_type = 'exam.paper.revised.v1'
                """, Integer.class, examId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT count(*) FROM exam_audit_logs WHERE exam_id = ? AND action = 'EXAM_PAPER_REVISION_PUBLISHED'
                """, Integer.class, examId)).isEqualTo(1);
        JsonNode discard = responseBody(mockMvc.perform(post("/api/v1/exams/{examId}/paper/revisions", examId)
                        .with(admin))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        mockMvc.perform(delete("/api/v1/exams/{examId}/paper/revisions/{snapshotId}",
                        examId, discard.get("id").asText()).with(admin))
                .andExpect(status().isNoContent());
        assertThat(jdbcTemplate.queryForObject("""
                SELECT count(*) FROM exam_audit_logs WHERE exam_id = ? AND action = 'EXAM_PAPER_REVISION_DISCARDED'
                """, Integer.class, examId)).isEqualTo(1);
    }

    @Test
    void attemptStartWaitsForConcurrentRevisionPublication() throws Exception {
        UUID organisationId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID examId = createPublishedExamWithAssignment(candidateId, organisationId);
        UUID revisionId = paperService.createRevision(
                organisationId, examId, actorId, true, UUID.randomUUID()).getId();
        CountDownLatch started = new CountDownLatch(1);
        try (var executor = Executors.newSingleThreadExecutor()) {
            var result = transactions.execute(status -> {
                jdbcTemplate.queryForObject("SELECT id FROM examinations WHERE id = ? FOR UPDATE", UUID.class, examId);
                var future = executor.submit(() -> {
                    started.countDown();
                    return candidateAttemptService.start(candidateId, examId, "test-token");
                });
                try {
                    assertThat(started.await(5, TimeUnit.SECONDS)).isTrue();
                    assertThatThrownBy(() -> future.get(300, TimeUnit.MILLISECONDS))
                            .isInstanceOf(TimeoutException.class);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException(exception);
                }
                paperService.publishRevision(organisationId, examId, revisionId, actorId, UUID.randomUUID());
                return future;
            });
            UUID attemptId = result.get(10, TimeUnit.SECONDS).attemptId();
            assertThat(jdbcTemplate.queryForObject(
                    "SELECT paper_snapshot_id FROM exam_attempts WHERE id = ?", UUID.class, attemptId))
                    .isEqualTo(revisionId);
        }
    }

    @Test
    void proctorAlertsAreScopedAndAcknowledgementIsIdempotent() throws Exception {
        UUID organisationId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID examId = createPublishedExamWithAssignment(candidateId, organisationId, false, true, true, true);
        var candidate = jwt().jwt(token -> token.subject(candidateId.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        var admin = adminToken(UUID.randomUUID(), organisationId);
        var wrongTenant = adminToken(UUID.randomUUID(), UUID.randomUUID());
        var proctor = jwt().jwt(token -> token.subject(UUID.randomUUID().toString())
                        .claim("organisation_id", organisationId.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_PROCTOR"));
        String attemptId = responseBody(mockMvc.perform(
                        post("/api/v1/candidate/exams/{examId}/attempts", examId).with(candidate))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("attemptId").asText();
        String eventPath = "/api/v1/candidate/exams/attempts/{attemptId}/proctor-events";
        mockMvc.perform(post(eventPath, attemptId).with(candidate).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventType":"WEBCAM_UNAVAILABLE","occurredAt":"%s","metadata":{}}
                                """.formatted(Instant.now())))
                .andExpect(status().isConflict());
        mockMvc.perform(post(eventPath, attemptId).with(candidate).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventType":"TAB_CHANGED","occurredAt":"%s","metadata":{}}
                                """.formatted(Instant.now())))
                .andExpect(status().isOk());
        String alertId = responseBody(mockMvc.perform(get("/api/v1/exams/{examId}/proctor-alerts", examId)
                        .with(proctor))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1))
                .andReturn().getResponse().getContentAsString()).get("content").get(0).get("eventId").asText();
        String acknowledge = "/api/v1/exams/{examId}/proctor-alerts/{eventId}/acknowledge";
        mockMvc.perform(get("/api/v1/exams/{examId}/proctor-alerts", examId).with(candidate))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(acknowledge, examId, alertId).with(wrongTenant))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(acknowledge, examId, alertId).with(proctor)).andExpect(status().isNoContent());
        mockMvc.perform(post(acknowledge, examId, alertId).with(admin)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/exams/{examId}/proctor-alerts", examId).with(proctor))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(0));
        mockMvc.perform(get("/api/v1/exams/{examId}/proctor-alerts", examId).with(proctor)
                        .param("unacknowledgedOnly", "false"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].acknowledgedAt").exists());
        assertThat(jdbcTemplate.queryForObject("""
                SELECT count(*) FROM exam_audit_logs WHERE exam_id = ? AND action = 'PROCTOR_ALERT_ACKNOWLEDGED'
                """, Integer.class, examId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject("SELECT status FROM exam_attempts WHERE id = ?",
                String.class, UUID.fromString(attemptId))).isEqualTo("IN_PROGRESS");
    }

    @Test
    void administratorsCanReadAndUpdateOtherOwnersExamsOnlyWithinTheirOrganisation() throws Exception {
        UUID organisationId = UUID.randomUUID();
        UUID ownerId = UUID.randomUUID();
        UUID categoryId = insertCategory();
        UUID examId = insertExam(organisationId, "OWNER-" + UUID.randomUUID(), categoryId, ownerId);
        RequestPostProcessor admin = adminToken(UUID.randomUUID(), organisationId);
        RequestPostProcessor otherTenantAdmin = adminToken(UUID.randomUUID(), UUID.randomUUID());
        RequestPostProcessor otherExaminer = jwt()
                .jwt(token -> token.subject(UUID.randomUUID().toString())
                        .claim("organisation_id", organisationId.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_EXAMINER"));

        mockMvc.perform(get("/api/v1/exams/{examId}", examId).with(admin))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/exams/{examId}", examId).with(otherExaminer))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/exams/{examId}", examId).with(otherTenantAdmin))
                .andExpect(status().isNotFound());
        mockMvc.perform(put("/api/v1/exams/{examId}", examId).with(admin)
                        .header("If-Match", "0")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"UPDATED-%s","name":"Updated exam","categoryId":"%s",
                                 "type":"OBJECTIVE","mode":"ONLINE","durationMinutes":60,"passingMarks":5}
                                """.formatted(UUID.randomUUID(), categoryId)))
                .andExpect(status().isOk());
    }

    @Test
    void onlyAdministratorsManageDelegationsAndExaminersNeedCurrentTenantAndRole() throws Exception {
        UUID organisationId = UUID.randomUUID();
        UUID examId = insertExam(organisationId, "DELEGATE-" + UUID.randomUUID(), insertCategory(),
                UUID.randomUUID());
        UUID examinerId = UUID.randomUUID();
        RequestPostProcessor admin = adminToken(UUID.randomUUID(), organisationId);
        RequestPostProcessor otherTenantAdmin = adminToken(UUID.randomUUID(), UUID.randomUUID());
        RequestPostProcessor examiner = jwt()
                .jwt(token -> token.subject(examinerId.toString())
                        .claim("organisation_id", organisationId.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_EXAMINER"));
        RequestPostProcessor wrongRole = jwt()
                .jwt(token -> token.subject(examinerId.toString())
                        .claim("organisation_id", organisationId.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_DEPARTMENT"));
        RequestPostProcessor otherTenantExaminer = jwt()
                .jwt(token -> token.subject(examinerId.toString())
                        .claim("organisation_id", UUID.randomUUID().toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_EXAMINER"));
        String path = "/api/v1/exams/{examId}/examiners/{examinerId}";
        mockMvc.perform(get("/api/v1/exams/{examId}", examId).with(examiner))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(path, examId, examinerId).with(examiner)).andExpect(status().isForbidden());
        mockMvc.perform(put(path, examId, examinerId).with(otherTenantAdmin)).andExpect(status().isNotFound());
        UUID correlationId = UUID.randomUUID();
        mockMvc.perform(put(path, examId, examinerId).with(admin)
                        .header("X-Correlation-ID", correlationId.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$.examinerId").value(examinerId.toString()));
        mockMvc.perform(get("/api/v1/exams/{examId}", examId).with(examiner)).andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/exams").with(examiner))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(1));
        mockMvc.perform(get("/api/v1/exams/{examId}/sections", examId).with(examiner))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/exams/{examId}/audit-logs", examId).with(examiner))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/exams/{examId}/proctor-events", examId).with(examiner))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/exams/{examId}", examId).with(wrongRole))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/exams/{examId}", examId).with(otherTenantExaminer))
                .andExpect(status().isNotFound());
        assertThat(jdbcTemplate.queryForObject("""
                SELECT count(*) FROM exam_audit_logs
                WHERE exam_id = ? AND action = 'EXAM_DELEGATION_GRANTED' AND correlation_id = ?
                """, Integer.class, examId, correlationId)).isEqualTo(1);
        mockMvc.perform(delete(path, examId, examinerId).with(admin)).andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/exams/{examId}", examId).with(examiner))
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
        mockMvc.perform(get("/api/v1/exam-categories/{categoryId}", categoryId).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.active").value(true));
        mockMvc.perform(put("/api/v1/exam-categories/{categoryId}", categoryId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"FLOW-UPDATED-%s","name":"Updated Flow Category"}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("Updated Flow Category"));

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
        mockMvc.perform(get("/api/v1/exams").with(admin)
                        .param("q", "API Flow").param("categoryId", categoryId)
                        .param("type", "OBJECTIVE").param("mode", "ONLINE"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1));
        mockMvc.perform(post("/api/v1/exams/{examId}/publish", UUID.randomUUID())
                        .with(jwt().authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                                "ROLE_EXAMINER"))))
                .andExpect(status().isForbidden());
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

        String settingsJson = """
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
                  "tabChangeMonitoring":true,
                  "resultVisibility":"AFTER_SUBMISSION",
                  "lateEntryPolicy":"DENY",
                  "lateEntryGraceMinutes":0,
                  "sessionRecoveryPolicy":"RESUME"
                }
                """;
        mockMvc.perform(post("/api/v1/exams/{examId}/settings/validate", examId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(settingsJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));
        mockMvc.perform(put("/api/v1/exams/{examId}/settings", examId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(settingsJson))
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
        mockMvc.perform(get("/api/v1/exams/{examId}/schedules/{scheduleId}", examId, scheduleId).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(scheduleId));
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
        Instant activeStartTime = Instant.now().minusSeconds(30);
        mockMvc.perform(post("/api/v1/exams/{examId}/schedules", examId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "startTime":"%s",
                                  "endTime":"%s",
                                  "timeZone":"UTC",
                                  "lateEntryAllowed":true
                                }
                                """.formatted(activeStartTime, activeStartTime.plusSeconds(3600))))
                .andExpect(status().isCreated());

        JsonNode snapshot = responseBody(mockMvc.perform(post("/api/v1/exams/{examId}/paper/snapshots", examId)
                        .with(admin))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        String snapshotId = snapshot.get("id").asText();
        mockMvc.perform(get("/api/v1/exams/{examId}/paper/snapshots", examId).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(snapshotId))
                .andExpect(jsonPath("$[0].version").value(1));
        mockMvc.perform(post("/api/v1/exams/{examId}/paper/snapshots/{snapshotId}/validate",
                        examId, snapshotId).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(false))
                .andExpect(jsonPath("$.errors").isArray());
        UUID questionVersionId = UUID.randomUUID();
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
                                """.formatted(sectionId, questionVersionId)))
                .andExpect(status().isCreated());
        mockMvc.perform(get("/api/v1/exams/{examId}/paper/snapshots/{snapshotId}/preview",
                        examId, snapshotId).with(admin))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/exams/{examId}/paper/question-bank/search", examId)
                        .with(admin).param("difficulty", "HARD").param("questionType", "CODING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].difficulty").value("HARD"))
                .andExpect(jsonPath("$[0].questionType").value("CODING"));
        mockMvc.perform(post("/api/v1/exams/{examId}/paper/snapshots/{snapshotId}/auto-select",
                        examId, snapshotId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "sectionId":"%s",
                                  "questionCount":2,
                                  "difficulty":"HARD",
                                  "questionType":"CODING",
                                  "marks":1
                                }
                                """.formatted(sectionId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].difficulty").value("HARD"));
        mockMvc.perform(post("/api/v1/exams/{examId}/paper/snapshots/{snapshotId}/validate",
                        examId, snapshotId).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true))
                .andExpect(jsonPath("$.errors").isEmpty());
        mockMvc.perform(get("/api/v1/exams/{examId}/sections", examId).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].questionCount").value(3))
                .andExpect(jsonPath("$[0].totalMarks").value(12));
        mockMvc.perform(get("/api/v1/exams/{examId}/sections/{sectionId}/rule", examId, sectionId)
                        .with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.selectionMode").value("AUTOMATIC"))
                .andExpect(jsonPath("$.targetQuestionCount").value(2))
                .andExpect(jsonPath("$.filterCriteria.difficulty").value("HARD"));
        assertThat(jdbcTemplate.queryForObject("""
                SELECT selection_criteria -> 'selections' -> 0 ->> 'strategy'
                FROM exam_paper_snapshots WHERE id = ?
                """, String.class, UUID.fromString(snapshotId))).isEqualTo("AUTOMATIC_FILTERED");

        mockMvc.perform(post("/api/v1/exams/{examId}/submit-review", examId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Ready for approval\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/exams/{examId}/return-to-draft", examId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Review changes requested\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("DRAFT"));
        mockMvc.perform(post("/api/v1/exams/{examId}/submit-review", examId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Updated for review\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/exams/{examId}/approve", examId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Approved\"}"))
                .andExpect(status().isOk());

        UUID candidateId = UUID.randomUUID();
        JsonNode assignment = responseBody(mockMvc.perform(post("/api/v1/exams/{examId}/assignments", examId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"candidateId":"%s","maxAttempts":1}
                                """.formatted(candidateId)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        mockMvc.perform(get("/api/v1/exams/{examId}/assignments", examId).with(admin))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/exams/{examId}/assignments/groups", examId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"groupId":"%s","maxAttempts":1}
                                """.formatted(UUID.randomUUID())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.requestedCount").value(1))
                .andExpect(jsonPath("$.assignedCount").value(1));

        JsonNode publishedPaper = responseBody(mockMvc.perform(post("/api/v1/exams/{examId}/publish", examId)
                        .with(admin)
                        .header("X-Correlation-ID", UUID.randomUUID().toString()))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(publishedPaper.get("status").asText()).isEqualTo("PUBLISHED");
        var candidate = jwt().jwt(token -> token
                        .subject(candidateId.toString())
                        .claim("role", "STUDENT")
                        .claim("aud", List.of("examination-service")))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority(
                        "ROLE_CANDIDATE"));
        JsonNode attempt = responseBody(mockMvc.perform(
                        post("/api/v1/candidate/exams/{examId}/attempts", examId).with(candidate))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String attemptId = attempt.get("attemptId").asText();
        mockMvc.perform(put("/api/v1/candidate/exams/attempts/{attemptId}/answers/{questionVersionId}",
                        attemptId, questionVersionId)
                        .with(candidate)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"option-1\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/candidate/exams/attempts/{attemptId}/proctor-events", attemptId)
                        .with(candidate)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"eventType":"TAB_CHANGED","occurredAt":"%s",
                                 "metadata":{"visibilityState":"hidden","tabChangeCount":1}}
                                """.formatted(Instant.now())))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/candidate/exams/attempts/{attemptId}/submit", attemptId)
                        .with(candidate))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.gradingStatus").value("COMPLETE"))
                .andExpect(jsonPath("$.score").isNumber());
        mockMvc.perform(get("/api/v1/candidate/exams/attempts/{attemptId}", attemptId).with(candidate))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.answers").isMap());
        mockMvc.perform(post("/api/v1/candidate/exams/{examId}/attempts", examId).with(candidate))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.attemptId").value(attemptId))
                .andExpect(jsonPath("$.status").value("SUBMITTED"));
        JsonNode publishedExam = responseBody(mockMvc.perform(get("/api/v1/exams/{examId}", examId).with(admin))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(publishedExam.get("status").asText()).isEqualTo("PUBLISHED");
        mockMvc.perform(get("/api/v1/exams/{examId}/audit-logs", examId).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content").isArray())
                .andExpect(jsonPath("$.content.length()").value(org.hamcrest.Matchers.greaterThan(0)));
        mockMvc.perform(post("/api/v1/exams/{examId}/assignments/{assignmentId}/cancel",
                        examId, assignment.get("id").asText())
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Candidate requested cancellation\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));
        assertThat(jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM exam_assignment_history
                WHERE assignment_id = ? AND new_status = 'CANCELLED'
                """, Integer.class, UUID.fromString(assignment.get("id").asText()))).isEqualTo(1);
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
        mockMvc.perform(post("/api/v1/exams/{examId}/archive", examId)
                        .with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reason\":\"Archived after completion\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ARCHIVED"));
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
        return createPublishedExamWithAssignment(candidateId, organisationId, false);
    }

    private UUID createPublishedExamWithAssignment(UUID candidateId, UUID organisationId, boolean shuffle) {
        return createPublishedExamWithAssignment(candidateId, organisationId, shuffle, true, true);
    }

    private UUID createPublishedExamWithAssignment(
            UUID candidateId, UUID organisationId, boolean shuffle, boolean allowBack, boolean allowReview) {
        return createPublishedExamWithAssignment(candidateId, organisationId, shuffle, allowBack, allowReview, false);
    }

    private UUID createPublishedExamWithAssignment(
            UUID candidateId, UUID organisationId, boolean shuffle, boolean allowBack, boolean allowReview,
            boolean tabMonitoring) {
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
        jdbcTemplate.update("""
                INSERT INTO exam_settings (exam_id, shuffle_questions, shuffle_options,
                    allow_back_navigation, allow_mark_for_review, tab_change_monitoring)
                VALUES (?, ?, ?, ?, ?, ?)
                """, examId, shuffle, shuffle, allowBack, allowReview, tabMonitoring);
        UUID sectionId = jdbcTemplate.queryForObject("""
                INSERT INTO exam_sections (exam_id, section_name, sequence_no)
                VALUES (?, 'Core', 1) RETURNING id
                """, UUID.class, examId);
        UUID snapshotId = jdbcTemplate.queryForObject("""
                INSERT INTO exam_paper_snapshots (exam_id, version_no, content_hash, created_by)
                VALUES (?, 1, 'sha256:test', ?) RETURNING id
                """, UUID.class, examId, creatorId);
        jdbcTemplate.update("""
                INSERT INTO exam_paper_items (
                    snapshot_id, exam_id, section_id, question_version_id, question_sequence, marks
                ) VALUES (?, ?, ?, ?, 1, 10)
                """, snapshotId, examId, sectionId, UUID.randomUUID());
        if (shuffle) {
            for (int sequence = 2; sequence <= 9; sequence++) {
                jdbcTemplate.update("""
                        INSERT INTO exam_paper_items (snapshot_id, exam_id, section_id, question_version_id,
                            question_sequence, marks) VALUES (?, ?, ?, ?, ?, 10)
                        """, snapshotId, examId, sectionId, UUID.randomUUID(), sequence);
            }
        }
        jdbcTemplate.update("""
                UPDATE exam_paper_snapshots SET status = 'PUBLISHED', published_at = CURRENT_TIMESTAMP
                WHERE id = ?
                """, snapshotId);
        jdbcTemplate.update("""
                UPDATE examinations SET status = 'PUBLISHED', published_by = ?,
                    published_at = CURRENT_TIMESTAMP, published_paper_snapshot_id = ?
                WHERE id = ?
                """, creatorId, snapshotId, examId);
        jdbcTemplate.update("""
                INSERT INTO exam_assignments (exam_id, candidate_id, max_attempts, assigned_by)
                VALUES (?, ?, 2, ?)
                """, examId, candidateId, creatorId);
        Instant start = Instant.now().minusSeconds(60);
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
