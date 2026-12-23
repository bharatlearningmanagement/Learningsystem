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
import com.lms.exam.bean.request.academic.StudentEnrolmentRequests.CreateEnrolmentRequest;
import com.lms.exam.bean.request.academic.StudentEnrolmentRequests.EnrolmentStatusRequest;
import com.lms.exam.bean.request.academic.StudentEnrolmentRequests.PromoteRequest;
import com.lms.exam.bean.request.academic.UniversityRequests.CreateUniversityRequest;
import com.lms.exam.domain.academic.AcademicPattern;
import com.lms.exam.domain.academic.DegreeLevel;
import com.lms.exam.domain.academic.StudentEnrolmentStatus;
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

import java.sql.DriverManager;
import java.time.LocalDate;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
class StudentEnrolmentServiceIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    private JdbcTemplate jdbc;
    private TransactionTemplate tx;
    private UniversityMasterService universityService;
    private AcademicMasterService academicService;
    private AcademicStructureService structureService;
    private StudentEnrolmentService enrolmentService;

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
        enrolmentService = new StudentEnrolmentServiceImpl(jdbc);
    }

    @Test
    void enrolsStudentGeneratesCodePromotesChecksEligibilityAndProtectsProgressionHistory() {
        UUID orgId = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID corr = UUID.randomUUID();

        var uni = tx.execute(s -> universityService.create(orgId, actor, corr, new CreateUniversityRequest(
                "ENR-UNI", "Enrolment University", "EU", null, UniversityType.PUBLIC, 1988,
                null, null, null, null, null, null, null, null, null, null, null, null, "UTC", true)));
        var dept = tx.execute(s -> academicService.createDepartment(orgId, actor, corr,
                new CreateDepartmentRequest(uni.id(), "CS", "Computer Science", null, null)));
        var pType = tx.execute(s -> academicService.createProgrammeType(orgId, actor, corr,
                new CreateProgrammeTypeRequest("REG", "Regular", null, false)));
        var bsc = tx.execute(s -> academicService.createDegree(orgId, actor, corr,
                new CreateDegreeRequest("BSC", "B.Sc.", DegreeLevel.UNDERGRADUATE, null)));
        var prog = tx.execute(s -> academicService.createProgramme(orgId, actor, corr,
                new CreateProgrammeRequest(bsc.id(), pType.id(), "BSC-CS", "B.Sc. Computer Science", null)));
        var offering = tx.execute(s -> academicService.createOffering(orgId, actor, corr,
                new CreateOfferingRequest(uni.id(), dept.id(), prog.id(), null, LocalDate.of(2026, 7, 1), null)));
        var structure = tx.execute(s -> structureService.createStructure(orgId, actor, corr,
                new CreateStructureRequest(offering.id(), 3, 6, AcademicPattern.SEMESTER, null, null, true)));
        var sessions = tx.execute(s -> structureService.generateSessions(orgId, actor, corr,
                new GenerateSessionsRequest(uni.id(), 2026, 7, 1, 2)));
        var semesters = structureService.listSemesters(orgId, structure.id(), null, null);

        var enrolment = tx.execute(s -> enrolmentService.enrol(orgId, actor, new CreateEnrolmentRequest(
                studentId, uni.id(), offering.id(), structure.id(), sessions.getFirst().id(),
                LocalDate.of(2026, 7, 15), null, null)));

        assertThat(enrolment.enrolmentCode()).startsWith("ENR-2026-BSC-");
        assertThat(enrolment.currentAcademicYear()).isEqualTo(1);
        assertThat(enrolment.currentSemesterNumber()).isEqualTo(1);
        assertThat(enrolment.expectedCompletionDate()).isEqualTo(LocalDate.of(2029, 7, 15));

        // Duplicate active enrolment rejected
        assertThatThrownBy(() -> tx.execute(s -> enrolmentService.enrol(orgId, actor, new CreateEnrolmentRequest(
                studentId, uni.id(), offering.id(), structure.id(), sessions.getFirst().id(),
                LocalDate.of(2026, 7, 16), null, null))))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("already has an active enrolment");

        // Eligible for semester 1, not yet eligible for semester 2
        assertThat(enrolmentService.checkExamEligibility(orgId, studentId, structure.id(), semesters.get(0).id()).eligible())
                .isTrue();
        assertThat(enrolmentService.checkExamEligibility(orgId, studentId, structure.id(), semesters.get(1).id()).eligible())
                .isFalse();

        // Promote to Semester 2
        var promoted = tx.execute(s -> enrolmentService.promote(orgId, enrolment.id(), actor,
                new PromoteRequest(enrolment.version(), sessions.get(1).id(), semesters.get(1).id(), 1, "Promoted with 1 backlog")));
        assertThat(promoted.currentSemesterNumber()).isEqualTo(2);
        assertThat(promoted.backlogCount()).isEqualTo(1);
        assertThat(enrolmentService.checkExamEligibility(orgId, studentId, structure.id(), semesters.get(1).id()).eligible())
                .isTrue();

        // Append-only progression history
        var history = enrolmentService.progressionHistory(orgId, enrolment.id());
        assertThat(history).hasSize(2);
        assertThat(history.getFirst().action()).isEqualTo("PROMOTED");
        assertThatThrownBy(() -> jdbc.update("DELETE FROM student_academic_progression WHERE id = ?", history.getFirst().id()))
                .hasMessageContaining("append-only");

        // Suspend makes ineligible
        var suspended = tx.execute(s -> enrolmentService.changeStatus(orgId, promoted.id(), actor,
                new EnrolmentStatusRequest(promoted.version(), StudentEnrolmentStatus.SUSPENDED, "Fee hold")));
        assertThat(enrolmentService.checkExamEligibility(orgId, studentId, structure.id(), semesters.get(1).id()).eligible())
                .isFalse();
        assertThat(suspended.enrolmentStatus()).isEqualTo(StudentEnrolmentStatus.SUSPENDED);
    }
}
