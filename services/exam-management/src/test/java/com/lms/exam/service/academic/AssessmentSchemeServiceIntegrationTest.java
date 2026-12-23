package com.lms.exam.service.academic;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.exam.application.ApiException;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateDegreeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateDepartmentRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateOfferingRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateProgrammeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateProgrammeTypeRequest;
import com.lms.exam.bean.request.academic.AcademicStructureRequests.CreateStructureRequest;
import com.lms.exam.bean.request.academic.AcademicStructureRequests.GenerateSessionsRequest;
import com.lms.exam.bean.request.academic.AssessmentSchemeRequests.CreateSchemeRequest;
import com.lms.exam.bean.request.academic.AssessmentSchemeRequests.LinkExamAcademicRequest;
import com.lms.exam.bean.request.academic.SubjectRequests.CreateMappingRequest;
import com.lms.exam.bean.request.academic.SubjectRequests.CreateSubjectRequest;
import com.lms.exam.bean.request.academic.UniversityRequests.CreateUniversityRequest;
import com.lms.exam.domain.academic.AcademicPattern;
import com.lms.exam.domain.academic.DegreeLevel;
import com.lms.exam.domain.academic.SubjectType;
import com.lms.exam.domain.academic.UniversityType;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.math.BigDecimal;
import java.sql.DriverManager;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
class AssessmentSchemeServiceIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    private JdbcTemplate jdbc;
    private TransactionTemplate tx;
    private UniversityMasterService universityService;
    private AcademicMasterService academicService;
    private AcademicStructureService structureService;
    private SubjectMasterService subjectService;
    private AssessmentSchemeService schemeService;

    @BeforeAll
    static void migrate() throws Exception {
        try (var conn = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var stmt = conn.createStatement()) {
            stmt.execute("CREATE EXTENSION IF NOT EXISTS btree_gist WITH SCHEMA public");
        }
        Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas("exam_management", "public")
                .defaultSchema("exam_management")
                .load()
                .migrate();
    }

    @BeforeEach
    void setup() {
        var ds = new SingleConnectionDataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword(), true);
        ds.setSchema("exam_management");
        jdbc = new JdbcTemplate(ds);
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        var mapper = new ObjectMapper().findAndRegisterModules();
        universityService = new UniversityMasterServiceImpl(jdbc, mapper);
        academicService = new AcademicMasterServiceImpl(jdbc, mapper);
        structureService = new AcademicStructureServiceImpl(jdbc, mapper);
        subjectService = new SubjectMasterServiceImpl(jdbc, mapper);
        schemeService = new AssessmentSchemeServiceImpl(jdbc);
    }

    @Test
    void validatesMarksSumVersionsApprovedSchemesGeneratesExamCodeAndLinksExam() {
        UUID orgId = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        UUID corr = UUID.randomUUID();

        var uni = tx.execute(s -> universityService.create(orgId, actor, corr, new CreateUniversityRequest(
                "ASM-UNI", "Assessment University", "AU", null, UniversityType.PUBLIC, 2000,
                null, null, null, null, null, null, null, null, null, null, null, null, "UTC", true)));
        var dept = tx.execute(s -> academicService.createDepartment(orgId, actor, corr,
                new CreateDepartmentRequest(uni.id(), "MATH", "Mathematics", null, null)));
        var pType = tx.execute(s -> academicService.createProgrammeType(orgId, actor, corr,
                new CreateProgrammeTypeRequest("REG", "Regular", null, false)));
        var bsc = tx.execute(s -> academicService.createDegree(orgId, actor, corr,
                new CreateDegreeRequest("BSC", "B.Sc.", DegreeLevel.UNDERGRADUATE, null)));
        var prog = tx.execute(s -> academicService.createProgramme(orgId, actor, corr,
                new CreateProgrammeRequest(bsc.id(), pType.id(), "BSC-MATH", "B.Sc. Math", null)));
        var offering = tx.execute(s -> academicService.createOffering(orgId, actor, corr,
                new CreateOfferingRequest(uni.id(), dept.id(), prog.id(), null, LocalDate.of(2026, 7, 1), null)));
        var structure = tx.execute(s -> structureService.createStructure(orgId, actor, corr,
                new CreateStructureRequest(offering.id(), 3, 6, AcademicPattern.SEMESTER, null, null, true)));
        var sessions = tx.execute(s -> structureService.generateSessions(orgId, actor, corr,
                new GenerateSessionsRequest(uni.id(), 2027, 7, 1, 1)));
        var sem1 = structureService.listSemesters(orgId, structure.id(), 1, null).getFirst();
        var sub = tx.execute(s -> subjectService.createSubject(orgId, actor, corr,
                new CreateSubjectRequest(uni.id(), "MATH", "Mathematics", null, SubjectType.THEORY, new BigDecimal("4.00"))));
        var mapping = tx.execute(s -> subjectService.createMapping(orgId, actor, corr,
                new CreateMappingRequest(structure.id(), sem1.id(), sub.id(), null, null, true, null, null)));

        // Reject invalid marks sum (70 + 20 != 100)
        assertThatThrownBy(() -> tx.execute(s -> schemeService.create(orgId, actor, new CreateSchemeRequest(
                structure.id(), mapping.id(), new BigDecimal("100"), new BigDecimal("40"),
                new BigDecimal("70"), BigDecimal.ZERO, new BigDecimal("20"), BigDecimal.ZERO, null, null))))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("must equal maximum marks");

        // Create and approve v1 (70 theory + 30 internal = 100)
        var v1 = tx.execute(s -> schemeService.create(orgId, actor, new CreateSchemeRequest(
                structure.id(), mapping.id(), new BigDecimal("100"), new BigDecimal("40"),
                new BigDecimal("70"), BigDecimal.ZERO, new BigDecimal("30"), BigDecimal.ZERO, null, null)));
        var v1Approved = tx.execute(s -> schemeService.approve(orgId, v1.id(), actor, v1.version()));
        assertThat(v1Approved.status()).isEqualTo("APPROVED");

        // Approving v2 retires v1 while keeping history
        var v2 = tx.execute(s -> schemeService.create(orgId, actor, new CreateSchemeRequest(
                structure.id(), mapping.id(), new BigDecimal("100"), new BigDecimal("35"),
                new BigDecimal("60"), BigDecimal.ZERO, new BigDecimal("40"), BigDecimal.ZERO, null, null)));
        var v2Approved = tx.execute(s -> schemeService.approve(orgId, v2.id(), actor, v2.version()));
        assertThat(v2Approved.schemeVersion()).isEqualTo(2);
        assertThat(schemeService.get(orgId, v1.id()).status()).isEqualTo("RETIRED");

        // Generate structured exam code
        String code = tx.execute(s -> schemeService.generateExamCode(orgId, sessions.getFirst().id(), mapping.id()));
        assertThat(code).matches("EXAM-2027-BSC-MATH-SEM01-\\d{3}");

        // Link draft examination to academic master data
        UUID catId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();
        jdbc.update("INSERT INTO exam_categories (id, category_code, category_name) VALUES (?, ?, ?)",
                catId, "SEM-" + UUID.randomUUID().toString().substring(0, 6), "Semester Exam");
        jdbc.update("""
                INSERT INTO examinations (id, organisation_id, exam_code, exam_name, category_id,
                    exam_type, exam_mode, duration_minutes, created_by)
                VALUES (?, ?, ?, 'Math Sem 1', ?, 'MIXED', 'ONLINE', 180, ?)
                """, examId, orgId, code, catId, actor);

        var linked = tx.execute(s -> schemeService.linkExam(orgId, examId, actor, new LinkExamAcademicRequest(
                uni.id(), dept.id(), sessions.getFirst().id(), offering.id(), structure.id(), sem1.id(),
                mapping.id(), v2Approved.id(), "REGULAR", null)));
        assertThat(linked.maximumMarks()).isEqualByComparingTo("100");
        assertThat(linked.assessmentSchemeId()).isEqualTo(v2Approved.id());
    }
}
