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
import com.lms.exam.service.proctoring.livemonitoring.MonitoringHeartbeatService;
import com.lms.exam.domain.QuestionDifficulty;
import com.lms.exam.service.questionbank.QuestionBankService;
import com.lms.exam.service.questionbank.LocalQuestionBankAdapter;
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
import java.nio.charset.StandardCharsets;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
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
    private MonitoringHeartbeatService heartbeats;

    @Autowired
    private TransactionTemplate transactions;

    @Autowired
    private LocalQuestionBankAdapter localQuestionBank;

    @Autowired
    private QuestionBankService localQuestions;

    @Autowired
    @Qualifier("questionBankQuestionProvider")
    private QuestionBankQuestionProvider localQuestionSearch;

    @TestConfiguration(proxyBeanMethods = false)
    static class TestSupport {
        @Bean
        @Primary
        QuestionPublicationVerifier testQuestionPublicationVerifier() {
            return (organisationId, questionVersionId) -> true;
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
        CandidateQuestionContentProvider testCandidateQuestionContentProvider(
                QuestionBankService questions,
                @Qualifier("candidateQuestionContentProvider") CandidateQuestionContentProvider localProvider) {
            return (organisationId, questionVersionId, accessToken) -> {
                if (questions.exists(organisationId, questionVersionId)) {
                    return localProvider.fetch(organisationId, questionVersionId, accessToken);
                }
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
            return (organisationId, filter, accessToken) -> java.util.stream.IntStream.range(0, filter.size())
                    .mapToObj(index -> new QuestionBankQuestionProvider.Question(
                            UUID.nameUUIDFromBytes(("test-question-" + index).getBytes()),
                            filter.difficulty() == null ? QuestionDifficulty.MEDIUM : filter.difficulty(),
                            filter.questionType() == null ? "MCQ" : filter.questionType(),
                            "Test question " + index))
                    .toList();
        }

        @Bean
        @Primary
        QuestionGrader testQuestionGrader(JdbcTemplate jdbc, QuestionBankService questions,
                @Qualifier("questionGrader") QuestionGrader localGrader) {
            return (examId, candidateId, attemptId, answers, accessToken) -> {
                UUID organisation = jdbc.queryForObject("SELECT organisation_id FROM examinations WHERE id = ?",
                        UUID.class, examId);
                if (!answers.isEmpty() && questions.exists(organisation, answers.getFirst().questionVersionId())) {
                    return localGrader.grade(examId, candidateId, attemptId, answers, accessToken);
                }
                return answers.stream()
                    .map(answer -> new QuestionGrader.GradeResult(
                            answer.questionVersionId(), BigDecimal.ONE.min(answer.marks())))
                    .toList();
            };
        }

        @Bean
        @Primary
        com.lms.exam.service.documentverification.DocumentMalwareScanner testDocumentMalwareScanner() {
            // No ClamAV instance is available in this test environment; treat all content
            // as clean so admit-card/evidence upload flows can be exercised end-to-end.
            // Fail-closed ClamAV behaviour itself is covered by ClamAvDocumentMalwareScannerTest.
            return document -> { };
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
        registry.add("proctoring.evidence.storage-path",
                () -> System.getProperty("java.io.tmpdir") + "/exam-management-test-evidence");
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
    void enrollmentCatalogIsTenantScopedAndOnlyAdminsCanChangeIt() throws Exception {
        UUID organisation = UUID.randomUUID();
        UUID otherOrganisation = UUID.randomUUID();
        var admin = adminToken(UUID.randomUUID(), organisation);
        var otherAdmin = adminToken(UUID.randomUUID(), otherOrganisation);
        var candidate = jwt().jwt(token -> token.subject(UUID.randomUUID().toString())
                        .claim("organisation_id", organisation.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        String path = "/api/v1/enrollment-catalog/institutions";
        String name = "{\"name\":\" Example College \"}";
        JsonNode institution = responseBody(mockMvc.perform(post(path).with(admin)
                        .contentType(MediaType.APPLICATION_JSON).content(name))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Example College"))
                .andReturn().getResponse().getContentAsString());
        String institutionId = institution.get("id").asText();
        mockMvc.perform(post(path).with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"example college\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(post(path).with(candidate).contentType(MediaType.APPLICATION_JSON).content(name))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(name))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get(path).with(candidate))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(institutionId));
        mockMvc.perform(get(path).with(otherAdmin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get(path).with(admin).param("size", "101"))
                .andExpect(status().isBadRequest());
        String courses = path + "/" + institutionId + "/courses";
        mockMvc.perform(post(courses).with(otherAdmin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Computing\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(courses).with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"Computing\"}"))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.name").value("Computing"));
        mockMvc.perform(post(courses).with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"computing\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(get(courses).with(candidate))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1));
        mockMvc.perform(get(courses).with(otherAdmin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        assertThatThrownBy(() -> jdbcTemplate.update("""
                INSERT INTO enrollment_courses (id, organisation_id, institution_id, name, created_by)
                VALUES (?, ?, ?, ?, ?)
                """, UUID.randomUUID(), otherOrganisation, UUID.fromString(institutionId), "Wrong tenant",
                UUID.randomUUID())).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    void enrolmentApplicationsRequireOwnershipAndTrackReviewHistory() throws Exception {
        UUID organisation = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        var student = jwt().jwt(token -> token.subject(studentId.toString())
                        .claim("organisation_id", organisation.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        var otherStudent = jwt().jwt(token -> token.subject(UUID.randomUUID().toString())
                        .claim("organisation_id", organisation.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        var admin = adminToken(UUID.randomUUID(), organisation);
        var otherAdmin = adminToken(UUID.randomUUID(), UUID.randomUUID());
        UUID institution = UUID.randomUUID();
        UUID course = UUID.randomUUID();
        jdbcTemplate.update("INSERT INTO enrollment_institutions (id, organisation_id, name, created_by) VALUES (?, ?, ?, ?)",
                institution, organisation, "College", UUID.randomUUID());
        jdbcTemplate.update("""
                INSERT INTO enrollment_courses (id, organisation_id, institution_id, name, created_by)
                VALUES (?, ?, ?, ?, ?)
                """, course, organisation, institution, "Computing", UUID.randomUUID());
        String details = """
                {"institutionId":"%s","courseId":"%s","academicYear":"2026-2027","semester":1}
                """.formatted(institution, course);
        String path = "/api/v1/enrollments";
        JsonNode draft = responseBody(mockMvc.perform(post(path).with(student).contentType(MediaType.APPLICATION_JSON)
                        .content(details)).andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn().getResponse().getContentAsString());
        String id = draft.get("id").asText();
        mockMvc.perform(post(path).with(student).contentType(MediaType.APPLICATION_JSON).content(details))
                .andExpect(status().isConflict());
        mockMvc.perform(get(path + "/{id}", id).with(otherStudent)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/admin/enrollments/{id}", id).with(otherAdmin)).andExpect(status().isNotFound());
        mockMvc.perform(post(path + "/{id}/submit", id).with(otherStudent)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(path + "/{id}/submit", id).with(student)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("SUBMITTED"))
                .andExpect(jsonPath("$.version").value(1));
        mockMvc.perform(post(path + "/{id}/submit", id).with(student)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":0}"))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/v1/admin/enrollments/pending").with(student)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/admin/enrollments/pending").with(admin).param("studentId", studentId.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].id").value(id));
        mockMvc.perform(post("/api/v1/admin/enrollments/{id}/review", id).with(admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":1}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UNDER_REVIEW"));
        mockMvc.perform(post("/api/v1/admin/enrollments/{id}/reject", id).with(admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":2,\"remarks\":\"Incomplete\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.rejectionReason").value("Incomplete"));
        mockMvc.perform(put(path + "/{id}", id).with(student).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":3,\"application\":" + details + "}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DRAFT"));
        mockMvc.perform(get("/api/v1/admin/enrollments/{id}/history", id).with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(5));
        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM enrollment_audit_logs WHERE enrollment_id = ?",
                UUID.fromString(id))).isInstanceOf(DataIntegrityViolationException.class);
        mockMvc.perform(post("/api/v1/admin/enrollments/{id}/approve", id).with(admin)
                        .contentType(MediaType.APPLICATION_JSON).content("{\"version\":4}"))
                .andExpect(status().isNotFound());
    }

    @Test
    void questionBankVersionsAreTenantScopedAndPublishedContentIsImmutable() throws Exception {
        UUID organisation = UUID.randomUUID();
        UUID subject = UUID.randomUUID();
        var admin = adminToken(UUID.randomUUID(), organisation);
        var department = jwt().jwt(token -> token.subject(UUID.randomUUID().toString())
                        .claim("organisation_id", organisation.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_DEPARTMENT"));
        var candidate = jwt().jwt(token -> token.subject(UUID.randomUUID().toString())
                        .claim("organisation_id", organisation.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        var otherTenant = adminToken(UUID.randomUUID(), UUID.randomUUID());
        String question = """
                {"subjectId":"%s","difficulty":"EASY","questionType":"SINGLE_CHOICE",
                 "text":"Which language?","options":[{"text":"Java","correct":true},{"text":"Ruby","correct":false}]}
                """.formatted(subject);
        JsonNode draft = responseBody(mockMvc.perform(post("/api/v1/question-bank/questions").with(department)
                        .contentType(MediaType.APPLICATION_JSON).content(question))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("DRAFT"))
                .andReturn().getResponse().getContentAsString());
        String version = draft.get("versionId").asText();
        String questionId = draft.get("questionId").asText();
        mockMvc.perform(get("/api/v1/question-bank/versions").with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/v1/question-bank/versions").with(admin).param("status", "DRAFT"))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].questionVersionId").value(version));
        mockMvc.perform(get("/api/v1/question-bank/versions").with(otherTenant).param("status", "DRAFT"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
        mockMvc.perform(get("/api/v1/question-bank/versions").with(candidate).param("status", "DRAFT"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/question-bank/versions/{id}/publish", version).with(department))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/question-bank/versions/{id}", version).with(candidate))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/question-bank/versions/{id}", version).with(otherTenant))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/question-bank/versions/{id}/publish", version).with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("PUBLISHED"));
        var filter = new QuestionBankQuestionProvider.Filter(QuestionDifficulty.EASY, null, "SINGLE_CHOICE", 10);
        assertThat(localQuestionSearch.search(organisation, filter, "token"))
                .extracting(QuestionBankQuestionProvider.Question::questionVersionId)
                .contains(UUID.fromString(version));
        assertThat(localQuestionSearch.search(organisation, filter, "token"))
                .filteredOn(result -> result.questionVersionId().equals(UUID.fromString(version)))
                .extracting(QuestionBankQuestionProvider.Question::text).containsExactly("Which language?");
        assertThat(localQuestionSearch.search(UUID.randomUUID(), filter, "token")).isEmpty();
        assertThatThrownBy(() -> localQuestionSearch.search(organisation,
                new QuestionBankQuestionProvider.Filter(null, UUID.randomUUID(), null, 10), "token"))
                .isInstanceOf(ApiException.class).hasMessageContaining("category filters");
        mockMvc.perform(get("/api/v1/question-bank/versions").with(admin).param("subjectId", subject.toString()))
                .andExpect(status().isOk()).andExpect(jsonPath("$[0].questionVersionId").value(version))
                .andExpect(jsonPath("$[0].options").doesNotExist());
        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE question_bank_options SET is_correct = false WHERE version_id = ?", UUID.fromString(version)))
                .isInstanceOf(DataIntegrityViolationException.class);
        mockMvc.perform(post("/api/v1/question-bank/questions/{id}/versions", questionId).with(department)
                        .contentType(MediaType.APPLICATION_JSON).content(question))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.versionNumber").value(2))
                .andExpect(jsonPath("$.status").value("DRAFT"));
    }

    @Test
    void localQuestionBankDeliversSafeContentAndGradesExactOptionSetsByOrganisation() {
        UUID organisation = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        var draft = localQuestions.create(organisation, UUID.randomUUID(), UUID.randomUUID(),
                QuestionDifficulty.EASY, "MULTIPLE_CHOICE", "Select both", List.of(
                        new QuestionBankService.OptionInput("First", true),
                        new QuestionBankService.OptionInput("Second", true),
                        new QuestionBankService.OptionInput("Third", false)));
        assertThat(localQuestionBank.publishable(organisation, draft.versionId())).isFalse();
        assertThatThrownBy(() -> localQuestionBank.candidateView(organisation, draft.versionId()))
                .isInstanceOf(ApiException.class);
        var published = localQuestions.publish(organisation, draft.versionId(), UUID.randomUUID());
        assertThat(localQuestionBank.publishable(organisation, published.versionId())).isTrue();
        assertThat(localQuestionBank.publishable(other, published.versionId())).isFalse();
        var view = localQuestionBank.candidateView(organisation, published.versionId());
        assertThat(view.content().asText()).isEqualTo("Select both");
        assertThat(view.options().toString()).doesNotContain("correct", "true", "false");
        assertThatThrownBy(() -> localQuestionBank.candidateView(other, published.versionId()))
                .isInstanceOf(ApiException.class);
        String first = published.options().get(0).id().toString();
        String second = published.options().get(1).id().toString();
        String answer = "[\"" + second + "\",\"" + first + "\"]";
        var right = new QuestionGrader.Answer(published.versionId(), answer, BigDecimal.TEN, BigDecimal.ONE);
        var partial = new QuestionGrader.Answer(published.versionId(), "[\"" + first + "\"]",
                BigDecimal.TEN, BigDecimal.ONE);
        assertThat(localQuestionBank.grade(organisation, List.of(right)).getFirst().awardedMarks())
                .isEqualByComparingTo("10");
        assertThat(localQuestionBank.grade(organisation, List.of(partial)).getFirst().awardedMarks())
                .isEqualByComparingTo("-1");
        assertThatThrownBy(() -> localQuestionBank.grade(other, List.of(right))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> localQuestionBank.grade(organisation, List.of(
                new QuestionGrader.Answer(published.versionId(), "[\"" + first + "\",\"" + first + "\"]",
                        BigDecimal.TEN, BigDecimal.ONE)))).isInstanceOf(ApiException.class);
        assertThat(localQuestionBank.grade(organisation, List.of(
                new QuestionGrader.Answer(published.versionId(), "[]", BigDecimal.TEN, BigDecimal.ONE)))
                .getFirst().awardedMarks()).isEqualByComparingTo("0");
        assertThatThrownBy(() -> localQuestionBank.grade(organisation, List.of(
                new QuestionGrader.Answer(published.versionId(), "[\"" + UUID.randomUUID() + "\"]",
                        BigDecimal.TEN, BigDecimal.ONE)))).isInstanceOf(ApiException.class);
    }

    @Test
    void questionSubjectNamesAreReusedWithinOrganisationAndRemainIsolated() throws Exception {
        UUID organisation = UUID.randomUUID();
        var admin = adminToken(UUID.randomUUID(), organisation);
        var other = adminToken(UUID.randomUUID(), UUID.randomUUID());
        var candidate = jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        String question = """
                {"subjectName":" Mathematics ","difficulty":"EASY","questionType":"SINGLE_CHOICE",
                 "text":"One plus one?","options":[{"text":"Two","correct":true},{"text":"Three","correct":false}]}
                """;
        JsonNode first = responseBody(mockMvc.perform(post("/api/v1/question-bank/questions").with(admin)
                        .contentType(MediaType.APPLICATION_JSON).content(question))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.subjectName").value("Mathematics"))
                .andReturn().getResponse().getContentAsString());
        String secondQuestion = question.replace(" Mathematics ", "mathematics");
        JsonNode second = responseBody(mockMvc.perform(post("/api/v1/question-bank/questions").with(admin)
                        .contentType(MediaType.APPLICATION_JSON).content(secondQuestion))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        assertThat(second.get("subjectId").asText()).isEqualTo(first.get("subjectId").asText());
        JsonNode foreign = responseBody(mockMvc.perform(post("/api/v1/question-bank/questions").with(other)
                        .contentType(MediaType.APPLICATION_JSON).content(question))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        assertThat(foreign.get("subjectId").asText()).isNotEqualTo(first.get("subjectId").asText());
        mockMvc.perform(get("/api/v1/question-bank/versions").with(admin)
                        .param("status", "DRAFT").param("subjectName", "MATHEMATICS"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
        mockMvc.perform(get("/api/v1/question-bank/versions").with(candidate).param("status", "DRAFT"))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/question-bank/questions/{id}/versions", first.get("questionId").asText())
                        .with(admin).contentType(MediaType.APPLICATION_JSON).content(question))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.subjectId").value(first.get("subjectId").asText()));
        mockMvc.perform(post("/api/v1/question-bank/questions").with(admin)
                        .contentType(MediaType.APPLICATION_JSON).content(question.replace(" Mathematics ", "   ")))
                .andExpect(status().isBadRequest());
        mockMvc.perform(post("/api/v1/question-bank/questions").with(admin)
                        .contentType(MediaType.APPLICATION_JSON).content(question.replace(
                                "\"subjectName\":\" Mathematics \"", "\"subjectId\":\"" + UUID.randomUUID()
                                        + "\",\"subjectName\":\"Mathematics\"")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void candidateReceivesLocalQuestionsAndSubmitsForLocalGrading() throws Exception {
        UUID organisation = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        var draft = localQuestions.create(organisation, UUID.randomUUID(), UUID.randomUUID(),
                QuestionDifficulty.EASY, "SINGLE_CHOICE", "Choose Java", List.of(
                        new QuestionBankService.OptionInput("Java", true),
                        new QuestionBankService.OptionInput("Other", false)));
        var question = localQuestions.publish(organisation, draft.versionId(), UUID.randomUUID());
        UUID examId = createPublishedExamWithAssignment(candidateId, organisation, false, true, true, false,
                question.versionId());
        UUID snapshotId = jdbcTemplate.queryForObject(
                "SELECT published_paper_snapshot_id FROM examinations WHERE id = ?", UUID.class, examId);
        mockMvc.perform(get("/api/v1/exams/{examId}/paper/snapshots/{snapshotId}/questions/{questionId}/content",
                        examId, snapshotId, question.versionId()).with(adminToken(UUID.randomUUID(), organisation)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content").value("Choose Java"))
                .andExpect(jsonPath("$.options").doesNotExist());
        var candidate = jwt().jwt(token -> token.subject(candidateId.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        var outsider = jwt().jwt(token -> token.subject(UUID.randomUUID().toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        mockMvc.perform(get("/api/v1/candidate/exams/{examId}/paper", examId).with(candidate))
                .andExpect(status().isConflict());
        JsonNode attempt = responseBody(mockMvc.perform(post("/api/v1/candidate/exams/{examId}/attempts", examId)
                        .with(candidate)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        String attemptId = attempt.get("attemptId").asText();
        mockMvc.perform(get("/api/v1/candidate/exams/{examId}/paper", examId).with(outsider))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/candidate/exams/{examId}/paper", examId).with(candidate))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.sections[0].questions[0].content").value("Choose Java"))
                .andExpect(jsonPath("$.sections[0].questions[0].options[0].text").value("Java"))
                .andExpect(jsonPath("$.sections[0].questions[0].options[0].correct").doesNotExist());
        mockMvc.perform(put("/api/v1/candidate/exams/attempts/{attemptId}/answers/{questionId}",
                        attemptId, question.versionId()).with(candidate).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"answer\":\"" + question.options().getFirst().id() + "\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/candidate/exams/attempts/{attemptId}/submit", attemptId).with(candidate))
                .andExpect(status().isOk()).andExpect(jsonPath("$.gradingStatus").value("COMPLETE"));
        assertThat(jdbcTemplate.queryForObject("SELECT score FROM exam_attempts WHERE id = ?", BigDecimal.class,
                UUID.fromString(attemptId))).isEqualByComparingTo("10");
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
    void candidateExamListExposesConfiguredCameraRequirementOnlyForAssignedExams() throws Exception {
        UUID organisation = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        createPublishedExamWithAssignment(candidateId, organisation, false, true, true,
                false, UUID.randomUUID(), "AFTER_PUBLICATION", true);
        createPublishedExamWithAssignment(candidateId, organisation, false, true, true,
                false, UUID.randomUUID(), "AFTER_PUBLICATION", false);
        createPublishedExamWithAssignment(UUID.randomUUID(), organisation, false, true, true,
                false, UUID.randomUUID(), "AFTER_PUBLICATION", true);
        var candidate = jwt().jwt(token -> token.subject(candidateId.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        JsonNode response = responseBody(mockMvc.perform(get("/api/v1/candidate/exams").with(candidate))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
        assertThat(response).hasSize(2);
        assertThat(response.get(0).get("webcamRequired").asBoolean()
                != response.get(1).get("webcamRequired").asBoolean()).isTrue();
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
    void heartbeatIsScopedRecoverableAndEndsWithAttempt() throws Exception {
        UUID organisation = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID examId = createPublishedExamWithAssignment(candidateId, organisation);
        var candidate = jwt().jwt(token -> token.subject(candidateId.toString())
                        .claim("organisation_id", organisation.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        var otherCandidate = jwt().jwt(token -> token.subject(UUID.randomUUID().toString())
                        .claim("organisation_id", organisation.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        var wrongTenant = jwt().jwt(token -> token.subject(candidateId.toString())
                        .claim("organisation_id", UUID.randomUUID().toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        var admin = adminToken(UUID.randomUUID(), organisation);
        var wrongAdmin = adminToken(UUID.randomUUID(), UUID.randomUUID());
        var proctor = jwt().jwt(token -> token.subject(UUID.randomUUID().toString())
                        .claim("organisation_id", organisation.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_PROCTOR"));
        UUID attemptId = UUID.fromString(responseBody(mockMvc.perform(
                        post("/api/v1/candidate/exams/{examId}/attempts", examId).with(candidate))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("attemptId").asText());
        String beat = "/api/v1/candidate/exams/attempts/{attemptId}/monitoring/heartbeat";
        String list = "/api/v1/exams/{examId}/monitoring/sessions";
        String history = "/api/v1/exams/{examId}/monitoring/sessions/{sessionId}/interruptions";
        mockMvc.perform(post(beat, attemptId).with(otherCandidate)).andExpect(status().isNotFound());
        mockMvc.perform(post(beat, attemptId).with(wrongTenant)).andExpect(status().isNotFound());
        UUID sessionId;
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> heartbeats.heartbeat(organisation, candidateId, attemptId));
            var second = executor.submit(() -> heartbeats.heartbeat(organisation, candidateId, attemptId));
            sessionId = first.get(10, TimeUnit.SECONDS).id();
            assertThat(second.get(10, TimeUnit.SECONDS).id()).isEqualTo(sessionId);
        }
        assertThat(jdbcTemplate.queryForObject("SELECT count(*) FROM monitoring_sessions WHERE attempt_id = ?",
                Integer.class, attemptId)).isEqualTo(1);
        mockMvc.perform(get(list, examId).with(proctor)).andExpect(status().isForbidden());
        mockMvc.perform(get(list, examId).with(wrongAdmin)).andExpect(status().isNotFound());
        mockMvc.perform(get(list, examId).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].connectionStatus").value("CONNECTED"));
        jdbcTemplate.update("UPDATE monitoring_sessions SET last_heartbeat_at = clock_timestamp() - interval '100 seconds' WHERE id = ?",
                sessionId);
        mockMvc.perform(get(list, examId).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].connectionStatus").value("INTERRUPTED"));
        mockMvc.perform(post(beat, attemptId).with(candidate)).andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(sessionId.toString()))
                .andExpect(jsonPath("$.connectionStatus").value("CONNECTED"));
        mockMvc.perform(get(history, examId, sessionId).with(wrongAdmin)).andExpect(status().isNotFound());
        mockMvc.perform(get(history, examId, sessionId).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
        assertThatThrownBy(() -> jdbcTemplate.update(
                "DELETE FROM monitoring_connection_interruptions WHERE session_id = ?", sessionId))
                .isInstanceOf(DataIntegrityViolationException.class);
        mockMvc.perform(post("/api/v1/candidate/exams/attempts/{attemptId}/submit", attemptId).with(candidate))
                .andExpect(status().isOk());
        mockMvc.perform(post(beat, attemptId).with(candidate)).andExpect(status().isConflict());
        mockMvc.perform(get(list, examId).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].connectionStatus").value("ENDED"));
    }

    @Test
    void technicalIncidentsRequireOwnershipAndAdministrativeReview() throws Exception {
        UUID organisation = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID examId = createPublishedExamWithAssignment(candidateId, organisation);
        var candidate = jwt().jwt(token -> token.subject(candidateId.toString())
                        .claim("organisation_id", organisation.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        var otherCandidate = jwt().jwt(token -> token.subject(UUID.randomUUID().toString())
                        .claim("organisation_id", organisation.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        var otherTenant = jwt().jwt(token -> token.subject(candidateId.toString())
                        .claim("organisation_id", UUID.randomUUID().toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        var admin = adminToken(UUID.randomUUID(), organisation);
        var wrongAdmin = adminToken(UUID.randomUUID(), UUID.randomUUID());
        var proctor = jwt().jwt(token -> token.subject(UUID.randomUUID().toString())
                        .claim("organisation_id", organisation.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_PROCTOR"));
        String attemptId = responseBody(mockMvc.perform(
                        post("/api/v1/candidate/exams/{examId}/attempts", examId).with(candidate))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("attemptId").asText();
        String reportPath = "/api/v1/candidate/exams/attempts/{attemptId}/incidents";
        String report = "{\"description\":\"Camera connection dropped\"}";
        mockMvc.perform(post(reportPath, attemptId).with(otherCandidate).contentType(MediaType.APPLICATION_JSON)
                        .content(report)).andExpect(status().isNotFound());
        mockMvc.perform(post(reportPath, attemptId).with(otherTenant).contentType(MediaType.APPLICATION_JSON)
                        .content(report)).andExpect(status().isNotFound());
        mockMvc.perform(post(reportPath, attemptId).with(candidate).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"description\":\"   \"}")).andExpect(status().isBadRequest());
        String incidentId = responseBody(mockMvc.perform(post(reportPath, attemptId).with(candidate)
                        .contentType(MediaType.APPLICATION_JSON).content(report))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.status").value("OPEN"))
                .andReturn().getResponse().getContentAsString()).get("id").asText();
        String listPath = "/api/v1/exams/{examId}/incidents";
        String historyPath = "/api/v1/exams/{examId}/incidents/{incidentId}/history";
        String reviewPath = "/api/v1/exams/{examId}/incidents/{incidentId}/review";
        mockMvc.perform(get(listPath, examId).with(candidate)).andExpect(status().isForbidden());
        mockMvc.perform(get(listPath, examId).with(proctor)).andExpect(status().isForbidden());
        mockMvc.perform(get(listPath, examId).with(wrongAdmin)).andExpect(status().isNotFound());
        mockMvc.perform(get(listPath, examId).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].candidateId").value(candidateId.toString()));
        mockMvc.perform(post(reviewPath, examId, incidentId).with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0,\"status\":\"RESOLVED\",\"notes\":\"Done\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(post(reviewPath, examId, incidentId).with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0,\"status\":\"UNDER_REVIEW\",\"notes\":\"Investigating\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.version").value(1));
        mockMvc.perform(post(reviewPath, examId, incidentId).with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0,\"status\":\"RESOLVED\",\"notes\":\"Done\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(post(reviewPath, examId, incidentId).with(wrongAdmin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":1,\"status\":\"RESOLVED\",\"notes\":\"Done\"}"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post(reviewPath, examId, incidentId).with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":1,\"status\":\"RESOLVED\",\"notes\":\"Resolved with candidate\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("RESOLVED"));
        mockMvc.perform(get(historyPath, examId, incidentId).with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(3));
        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM monitoring_incident_history WHERE incident_id = ?",
                UUID.fromString(incidentId))).isInstanceOf(DataIntegrityViolationException.class);
        mockMvc.perform(post("/api/v1/candidate/exams/attempts/{attemptId}/submit", attemptId).with(candidate))
                .andExpect(status().isOk());
        mockMvc.perform(post(reportPath, attemptId).with(candidate).contentType(MediaType.APPLICATION_JSON)
                        .content(report)).andExpect(status().isConflict());
    }

    @Test
    void admitCardUploadRequiresOwnershipValidationAndSupportsResubmissionAfterRejection() throws Exception {
        UUID organisation = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID examId = createPublishedExamWithAssignment(candidateId, organisation);
        var candidate = jwt().jwt(token -> token.subject(candidateId.toString())
                        .claim("organisation_id", organisation.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        var otherTenant = jwt().jwt(token -> token.subject(candidateId.toString())
                        .claim("organisation_id", UUID.randomUUID().toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        var admin = adminToken(UUID.randomUUID(), organisation);
        var wrongAdmin = adminToken(UUID.randomUUID(), UUID.randomUUID());

        String uploadPath = "/api/v1/candidate/exams/{examId}/admit-card";
        MockMultipartFile validPdf = new MockMultipartFile("file", "admit-card.pdf", "application/pdf",
                "%PDF-1.4 admit card body".getBytes(StandardCharsets.UTF_8));
        MockMultipartFile fakePdf = new MockMultipartFile("file", "admit-card.pdf", "application/pdf",
                "not actually a pdf".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart(uploadPath, examId).file(fakePdf).with(candidate)
                        .param("declaredName", "Jane Candidate").param("declaredEnrolmentNumber", "ENR-001"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(multipart(uploadPath, examId).file(validPdf).with(otherTenant)
                        .param("declaredName", "Jane Candidate").param("declaredEnrolmentNumber", "ENR-001"))
                .andExpect(status().isNotFound());

        String admitCardId = responseBody(mockMvc.perform(multipart(uploadPath, examId).file(validPdf).with(candidate)
                        .param("declaredName", "Jane Candidate").param("declaredEnrolmentNumber", "ENR-001"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_REVIEW"))
                .andExpect(jsonPath("$.extractionStatus").value("UNAVAILABLE"))
                .andReturn().getResponse().getContentAsString()).get("id").asText();

        mockMvc.perform(multipart(uploadPath, examId).file(validPdf).with(candidate)
                        .param("declaredName", "Jane Candidate").param("declaredEnrolmentNumber", "ENR-001"))
                .andExpect(status().isConflict());
        mockMvc.perform(get(uploadPath, examId).with(candidate)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(admitCardId));

        String listPath = "/api/v1/exams/{examId}/admit-cards";
        String historyPath = "/api/v1/exams/{examId}/admit-cards/{admitCardId}/history";
        String reviewPath = "/api/v1/exams/{examId}/admit-cards/{admitCardId}/review";
        mockMvc.perform(get(listPath, examId).with(candidate)).andExpect(status().isForbidden());
        mockMvc.perform(get(listPath, examId).with(wrongAdmin)).andExpect(status().isNotFound());
        mockMvc.perform(get(listPath, examId).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$[0].candidateId").value(candidateId.toString()));

        mockMvc.perform(post(reviewPath, examId, admitCardId).with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":5,\"status\":\"REJECTED\",\"notes\":\"Blurry photo\"}"))
                .andExpect(status().isConflict());
        mockMvc.perform(post(reviewPath, examId, admitCardId).with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":0,\"status\":\"REJECTED\",\"notes\":\"Blurry photo\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("REJECTED"));
        mockMvc.perform(post(reviewPath, examId, admitCardId).with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":1,\"status\":\"APPROVED\",\"notes\":\"Second look\"}"))
                .andExpect(status().isConflict());

        String resubmittedId = responseBody(mockMvc.perform(multipart(uploadPath, examId).file(validPdf).with(candidate)
                        .param("declaredName", "Jane Candidate").param("declaredEnrolmentNumber", "ENR-001"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("PENDING_REVIEW"))
                .andReturn().getResponse().getContentAsString()).get("id").asText();
        assertThat(resubmittedId).isEqualTo(admitCardId);

        mockMvc.perform(post(reviewPath, examId, admitCardId).with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"version\":2,\"status\":\"APPROVED\",\"notes\":\"Looks good now\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));
        mockMvc.perform(get(historyPath, examId, admitCardId).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));
        assertThatThrownBy(() -> jdbcTemplate.update("DELETE FROM admit_card_verifications WHERE admit_card_id = ?",
                UUID.fromString(admitCardId))).isInstanceOf(DataIntegrityViolationException.class);
        assertThatThrownBy(() -> jdbcTemplate.update("UPDATE proctoring_evidence SET sha256_hash = ? WHERE id = (" +
                "SELECT evidence_id FROM exam_admit_cards WHERE id = ?)",
                "0".repeat(64), UUID.fromString(admitCardId))).isInstanceOf(DataIntegrityViolationException.class);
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
    void submittedAttemptsCanBeReviewedAndResultsReleasedWithoutLeakingToCandidates() throws Exception {
        UUID organisation = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID examId = createPublishedExamWithAssignment(candidateId, organisation);
        UUID questionId = jdbcTemplate.queryForObject(
                "SELECT question_version_id FROM exam_paper_items WHERE exam_id = ?", UUID.class, examId);
        var candidate = jwt().jwt(token -> token.subject(candidateId.toString())
                        .claim("organisation_id", organisation.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        var otherCandidate = jwt().jwt(token -> token.subject(UUID.randomUUID().toString())
                        .claim("organisation_id", organisation.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        var admin = adminToken(UUID.randomUUID(), organisation);
        var otherAdmin = adminToken(UUID.randomUUID(), UUID.randomUUID());
        String attemptId = responseBody(mockMvc.perform(post("/api/v1/candidate/exams/{examId}/attempts", examId)
                        .with(candidate)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                .get("attemptId").asText();
        mockMvc.perform(put("/api/v1/candidate/exams/attempts/{attemptId}/answers/{questionId}", attemptId, questionId)
                        .with(candidate).contentType(MediaType.APPLICATION_JSON).content("{\"answer\":\"option-1\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/candidate/exams/attempts/{attemptId}/submit", attemptId).with(candidate))
                .andExpect(status().isOk()).andExpect(jsonPath("$.score").doesNotExist())
                .andExpect(jsonPath("$.outcome").doesNotExist());
        String list = "/api/v1/exams/{examId}/submitted-attempts";
        String detail = "/api/v1/exams/{examId}/submitted-attempts/{attemptId}";
        mockMvc.perform(get(list, examId).with(candidate)).andExpect(status().isForbidden());
        mockMvc.perform(get(list, examId).with(otherAdmin)).andExpect(status().isNotFound());
        mockMvc.perform(get(detail, examId, attemptId).with(otherAdmin)).andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/candidate/exams/attempts/{attemptId}", attemptId).with(otherCandidate))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(list, examId).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.content[0].candidateId").value(candidateId.toString()))
                .andExpect(jsonPath("$.content[0].outcome").value("FAIL"));
        mockMvc.perform(get(detail, examId, attemptId).with(admin)).andExpect(status().isOk())
                .andExpect(jsonPath("$.questions[0].answer").value("option-1"))
                .andExpect(jsonPath("$.questions[0].content.answerKey").doesNotExist())
                .andExpect(jsonPath("$.questions[0].options[0].isCorrect").doesNotExist());
        UUID secondCandidateId = UUID.randomUUID();
        jdbcTemplate.update("""
                INSERT INTO exam_assignments (exam_id, candidate_id, assigned_by) VALUES (?, ?, ?)
                """, examId, secondCandidateId, UUID.randomUUID());
        var secondCandidate = jwt().jwt(token -> token.subject(secondCandidateId.toString())
                        .claim("organisation_id", organisation.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        String secondAttempt = responseBody(mockMvc.perform(post("/api/v1/candidate/exams/{examId}/attempts", examId)
                        .with(secondCandidate)).andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString()).get("attemptId").asText();
        mockMvc.perform(post("/api/v1/exams/{examId}/results/publish", examId).with(admin))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/exams/{examId}/close", examId).with(admin)).andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/exams/{examId}/results/publish", examId).with(admin))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/candidate/exams/attempts/{attemptId}/submit", secondAttempt)
                        .with(secondCandidate)).andExpect(status().isOk());
        jdbcTemplate.update("UPDATE exam_attempts SET grading_status = 'PENDING', score = NULL WHERE id = ?",
                UUID.fromString(secondAttempt));
        mockMvc.perform(post("/api/v1/exams/{examId}/results/publish", examId).with(admin))
                .andExpect(status().isConflict());
        jdbcTemplate.update("UPDATE exam_attempts SET grading_status = 'COMPLETE', score = 0 WHERE id = ?",
                UUID.fromString(secondAttempt));
        mockMvc.perform(post("/api/v1/exams/{examId}/results/publish", examId).with(candidate))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/exams/{examId}/results/publish", examId).with(admin))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/exams/{examId}/results/publish", examId).with(admin))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/v1/candidate/exams/attempts/{attemptId}", attemptId).with(candidate))
                .andExpect(status().isOk()).andExpect(jsonPath("$.score").value(1))
                .andExpect(jsonPath("$.outcome").value("FAIL"))
                .andExpect(jsonPath("$.examName").value("Candidate Accessible Exam"));
    }

    @Test
    void candidateOutcomeFollowsVisibilityPolicy() throws Exception {
        UUID organisation = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        var candidate = jwt().jwt(token -> token.subject(candidateId.toString())
                        .claim("organisation_id", organisation.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        var admin = adminToken(UUID.randomUUID(), organisation);
        for (String visibility : List.of("AFTER_SUBMISSION", "ADMIN_ONLY")) {
            UUID examId = createPublishedExamWithAssignment(candidateId, organisation, false, true, true,
                    false, UUID.randomUUID(), visibility);
            String attemptId = responseBody(mockMvc.perform(post("/api/v1/candidate/exams/{examId}/attempts", examId)
                            .with(candidate)).andExpect(status().isOk()).andReturn().getResponse().getContentAsString())
                    .get("attemptId").asText();
            var submission = mockMvc.perform(post("/api/v1/candidate/exams/attempts/{attemptId}/submit", attemptId)
                    .with(candidate)).andExpect(status().isOk());
            if (visibility.equals("AFTER_SUBMISSION")) {
                submission.andExpect(jsonPath("$.score").value(0))
                        .andExpect(jsonPath("$.outcome").value("FAIL"));
            } else {
                submission.andExpect(jsonPath("$.score").doesNotExist())
                        .andExpect(jsonPath("$.outcome").doesNotExist());
                mockMvc.perform(post("/api/v1/exams/{examId}/close", examId).with(admin)).andExpect(status().isOk());
                mockMvc.perform(post("/api/v1/exams/{examId}/results/publish", examId).with(admin))
                        .andExpect(status().isOk());
                mockMvc.perform(get("/api/v1/candidate/exams/attempts/{attemptId}", attemptId).with(candidate))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.score").doesNotExist())
                        .andExpect(jsonPath("$.outcome").doesNotExist());
                mockMvc.perform(get("/api/v1/exams/{examId}/submitted-attempts", examId).with(admin))
                        .andExpect(status().isOk()).andExpect(jsonPath("$.content[0].outcome").value("FAIL"));
            }
        }
    }

    @Test
    void administratorsCanRemoveDraftWithRelatedRecordsAndRetainItsHistory() throws Exception {
        UUID organisation = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        UUID category = insertCategory();
        String code = "DELETE-" + UUID.randomUUID();
        var admin = adminToken(actor, organisation);
        JsonNode exam = responseBody(mockMvc.perform(post("/api/v1/exams").with(admin)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"%s","name":"Draft to remove","categoryId":"%s",
                                 "type":"OBJECTIVE","mode":"ONLINE","durationMinutes":60,"passingMarks":5}
                                """.formatted(code, category)))
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString());
        UUID examId = UUID.fromString(exam.get("id").asText());
        UUID section = jdbcTemplate.queryForObject("""
                INSERT INTO exam_sections (exam_id, section_name, sequence_no)
                VALUES (?, 'MCQ', 1) RETURNING id
                """, UUID.class, examId);
        UUID snapshot = jdbcTemplate.queryForObject("""
                INSERT INTO exam_paper_snapshots (exam_id, version_no, content_hash, created_by)
                VALUES (?, 1, 'pending', ?) RETURNING id
                """, UUID.class, examId, actor);
        jdbcTemplate.update("""
                INSERT INTO exam_paper_items (snapshot_id, exam_id, section_id, question_version_id,
                    question_sequence, marks) VALUES (?, ?, ?, ?, 1, 10)
                """, snapshot, examId, section, UUID.randomUUID());
        Instant start = Instant.now().plusSeconds(3600);
        jdbcTemplate.update("""
                INSERT INTO exam_schedules (exam_id, start_time, end_time) VALUES (?, ?, ?)
                """, examId, Timestamp.from(start), Timestamp.from(start.plusSeconds(3600)));
        mockMvc.perform(post("/api/v1/exams/{examId}/submit-review", examId).with(admin))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/exams/{examId}", examId).with(admin))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/exams/{examId}/return-to-draft", examId).with(admin))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/v1/exams/{examId}", examId)
                        .with(adminToken(UUID.randomUUID(), UUID.randomUUID())))
                .andExpect(status().isNotFound());
        mockMvc.perform(delete("/api/v1/exams/{examId}", examId).with(jwt()
                        .jwt(token -> token.subject(actor.toString()).claim("organisation_id", organisation.toString()))
                        .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_EXAMINER"))))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/v1/exams/{examId}", examId).with(admin))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/v1/exams/{examId}", examId).with(admin))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/exams/{examId}/sections", examId).with(admin))
                .andExpect(status().isNotFound());
        mockMvc.perform(get("/api/v1/exams").with(admin).param("q", code))
                .andExpect(status().isOk()).andExpect(jsonPath("$.content.length()").value(0));
        mockMvc.perform(delete("/api/v1/exams/{examId}", examId).with(admin))
                .andExpect(status().isNotFound());
        assertThat(jdbcTemplate.queryForObject(
                "SELECT deleted_at IS NOT NULL FROM examinations WHERE id = ?", Boolean.class, examId)).isTrue();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM exam_settings WHERE exam_id = ?", Integer.class, examId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM exam_paper_items WHERE exam_id = ?", Integer.class, examId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM exam_schedules WHERE exam_id = ?", Integer.class, examId)).isEqualTo(1);
        assertThat(jdbcTemplate.queryForObject(
                "SELECT count(*) FROM exam_status_history WHERE exam_id = ?", Integer.class, examId)).isEqualTo(2);
        assertThat(jdbcTemplate.queryForObject("""
                SELECT count(*) FROM exam_audit_logs WHERE exam_id = ? AND action IN ('EXAM_CREATED', 'EXAM_DELETED')
                """, Integer.class, examId)).isEqualTo(2);
        mockMvc.perform(post("/api/v1/exams").with(admin).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"code":"%s","name":"Replacement","categoryId":"%s",
                                 "type":"OBJECTIVE","mode":"ONLINE","durationMinutes":60,"passingMarks":5}
                                """.formatted(code, category)))
                .andExpect(status().isCreated());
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
        String contentPath = "/api/v1/exams/{examId}/paper/snapshots/{snapshotId}/questions/{questionId}/content";
        mockMvc.perform(get(contentPath, examId, snapshotId, questionVersionId).with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.text").value("Which language runs on the JVM?"))
                .andExpect(jsonPath("$.content.answerKey").doesNotExist())
                .andExpect(jsonPath("$.options").doesNotExist());
        mockMvc.perform(get(contentPath, examId, snapshotId, UUID.randomUUID()).with(admin))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(contentPath, examId, snapshotId, questionVersionId)
                        .with(adminToken(UUID.randomUUID(), UUID.randomUUID())))
                .andExpect(status().isNotFound());
        var candidateForContent = jwt().jwt(token -> token.subject(UUID.randomUUID().toString())
                        .claim("organisation_id", organisationId.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_CANDIDATE"));
        mockMvc.perform(get(contentPath, examId, snapshotId, questionVersionId).with(candidateForContent))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/exams/{examId}/paper/question-bank/search", examId)
                        .with(admin).param("difficulty", "HARD").param("questionType", "CODING"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].difficulty").value("HARD"))
                .andExpect(jsonPath("$[0].questionType").value("CODING"))
                .andExpect(jsonPath("$[0].text").value("Test question 0"));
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
    void approvedExamCanBeReturnedToDraftByAdminAndRequiresNewApprovalToPublish() throws Exception {
        UUID organisation = UUID.randomUUID();
        UUID owner = UUID.randomUUID();
        UUID adminId = UUID.randomUUID();
        UUID examId = insertExam(organisation, "WITHDRAW-" + UUID.randomUUID(), insertCategory(), owner);
        jdbcTemplate.update("INSERT INTO exam_settings (exam_id) VALUES (?)", examId);
        UUID section = jdbcTemplate.queryForObject("""
                INSERT INTO exam_sections (exam_id, section_name, sequence_no)
                VALUES (?, 'MCQ', 1) RETURNING id
                """, UUID.class, examId);
        UUID snapshot = jdbcTemplate.queryForObject("""
                INSERT INTO exam_paper_snapshots (exam_id, version_no, content_hash, created_by)
                VALUES (?, 1, 'pending', ?) RETURNING id
                """, UUID.class, examId, owner);
        Instant start = Instant.now().plusSeconds(3600);
        jdbcTemplate.update("""
                INSERT INTO exam_schedules (exam_id, start_time, end_time, time_zone)
                VALUES (?, ?, ?, 'UTC')
                """, examId, Timestamp.from(start), Timestamp.from(start.plusSeconds(3600)));
        jdbcTemplate.update("UPDATE examinations SET status = 'APPROVED', approved_by = ? WHERE id = ?", adminId, examId);
        var examiner = jwt().jwt(token -> token.subject(owner.toString())
                        .claim("organisation_id", organisation.toString()))
                .authorities(new org.springframework.security.core.authority.SimpleGrantedAuthority("ROLE_EXAMINER"));
        var admin = adminToken(adminId, organisation);
        mockMvc.perform(post("/api/v1/exams/{examId}/publish", examId).with(admin))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.detail").value("Question paper must contain at least one question"));
        mockMvc.perform(post("/api/v1/exams/{examId}/return-to-draft", examId).with(examiner))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/exams/{examId}/return-to-draft", examId)
                        .with(adminToken(UUID.randomUUID(), UUID.randomUUID())))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/v1/exams/{examId}/return-to-draft", examId).with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("DRAFT"));
        assertThat(jdbcTemplate.queryForObject("SELECT approved_by FROM examinations WHERE id = ?",
                UUID.class, examId)).isNull();
        assertThat(jdbcTemplate.queryForObject("""
                SELECT count(*) FROM exam_status_history WHERE exam_id = ?
                AND previous_status = 'APPROVED' AND new_status = 'DRAFT'
                """, Integer.class, examId)).isEqualTo(1);
        mockMvc.perform(post("/api/v1/exams/{examId}/publish", examId).with(admin))
                .andExpect(status().isConflict());
        mockMvc.perform(post("/api/v1/exams/{examId}/paper/snapshots/{snapshotId}/items", examId, snapshot)
                        .with(admin).contentType(MediaType.APPLICATION_JSON).content("""
                                {"sectionId":"%s","questionVersionId":"%s","sequence":1,"marks":10}
                                """.formatted(section, UUID.randomUUID())))
                .andExpect(status().isCreated());
        mockMvc.perform(post("/api/v1/exams/{examId}/submit-review", examId).with(admin))
                .andExpect(status().isOk());
        mockMvc.perform(post("/api/v1/exams/{examId}/approve", examId).with(admin))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));
        mockMvc.perform(post("/api/v1/exams/{examId}/publish", examId).with(admin))
                .andExpect(status().isOk());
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
        return createPublishedExamWithAssignment(candidateId, organisationId, shuffle, allowBack, allowReview,
                tabMonitoring, UUID.randomUUID());
    }

    private UUID createPublishedExamWithAssignment(
            UUID candidateId, UUID organisationId, boolean shuffle, boolean allowBack, boolean allowReview,
            boolean tabMonitoring, UUID questionVersionId) {
        return createPublishedExamWithAssignment(candidateId, organisationId, shuffle, allowBack, allowReview,
                tabMonitoring, questionVersionId, "AFTER_PUBLICATION");
    }

    private UUID createPublishedExamWithAssignment(
            UUID candidateId, UUID organisationId, boolean shuffle, boolean allowBack, boolean allowReview,
            boolean tabMonitoring, UUID questionVersionId, String resultVisibility) {
        return createPublishedExamWithAssignment(candidateId, organisationId, shuffle, allowBack, allowReview,
                tabMonitoring, questionVersionId, resultVisibility, false);
    }

    private UUID createPublishedExamWithAssignment(
            UUID candidateId, UUID organisationId, boolean shuffle, boolean allowBack, boolean allowReview,
            boolean tabMonitoring, UUID questionVersionId, String resultVisibility, boolean webcamRequired) {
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
                    allow_back_navigation, allow_mark_for_review, tab_change_monitoring, result_visibility, webcam_required)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, examId, shuffle, shuffle, allowBack, allowReview, tabMonitoring, resultVisibility, webcamRequired);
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
                """, snapshotId, examId, sectionId, questionVersionId);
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
