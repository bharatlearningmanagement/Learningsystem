package com.lms.exam.service.academic;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.exam.application.ApiException;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateDegreeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateDepartmentRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateOfferingRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateProgrammeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateProgrammeTypeRequest;
import com.lms.exam.bean.request.academic.AcademicStructureRequests.CreatePhaseRequest;
import com.lms.exam.bean.request.academic.AcademicStructureRequests.CreateStructureRequest;
import com.lms.exam.bean.request.academic.AcademicStructureRequests.GenerateSessionsRequest;
import com.lms.exam.bean.request.academic.UniversityRequests.CreateUniversityRequest;
import com.lms.exam.domain.academic.AcademicPattern;
import com.lms.exam.domain.academic.DegreeLevel;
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
class AcademicStructureServiceIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    private JdbcTemplate jdbc;
    private TransactionTemplate tx;
    private UniversityMasterService universityService;
    private AcademicMasterService academicService;
    private AcademicStructureService structureService;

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
    }

    @Test
    void supportsIntegratedProgrammePhasesDynamicYearsSemestersAndSessionGeneration() {
        UUID orgId = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        UUID corr = UUID.randomUUID();

        var uni = tx.execute(s -> universityService.create(orgId, actor, corr, new CreateUniversityRequest(
                "STR-UNI", "Structure University", "SU", null, UniversityType.CENTRAL, 1970,
                null, null, null, null, null, null, null, null, null, null, null, null, "Asia/Kolkata", true)));
        var dept = tx.execute(s -> academicService.createDepartment(orgId, actor, corr,
                new CreateDepartmentRequest(uni.id(), "MATH", "Department of Mathematics", null, null)));
        var intType = tx.execute(s -> academicService.createProgrammeType(orgId, actor, corr,
                new CreateProgrammeTypeRequest("INT", "Integrated", null, true)));
        var bsc = tx.execute(s -> academicService.createDegree(orgId, actor, corr,
                new CreateDegreeRequest("BSC", "Bachelor of Science", DegreeLevel.UNDERGRADUATE, null)));
        var msc = tx.execute(s -> academicService.createDegree(orgId, actor, corr,
                new CreateDegreeRequest("MSC", "Master of Science", DegreeLevel.POSTGRADUATE, null)));
        var bscMsc = tx.execute(s -> academicService.createProgramme(orgId, actor, corr,
                new CreateProgrammeRequest(bsc.id(), intType.id(), "BSC-MSC", "Integrated B.Sc. + M.Sc.", null)));
        var offering = tx.execute(s -> academicService.createOffering(orgId, actor, corr,
                new CreateOfferingRequest(uni.id(), dept.id(), bscMsc.id(), null, LocalDate.of(2026, 7, 1), null)));

        // Create 5-year, 10-semester structure with auto-generated terms
        var structure = tx.execute(s -> structureService.createStructure(orgId, actor, corr,
                new CreateStructureRequest(offering.id(), 5, 10, AcademicPattern.SEMESTER,
                        LocalDate.of(2026, 7, 1), null, true)));
        assertThat(structure.structureVersion()).isEqualTo(1);

        // Verify Years 1..5 (no Year 0) and Semesters 1..10
        var years = structureService.listYears(orgId, structure.id());
        assertThat(years).extracting(y -> y.yearNumber()).containsExactly(1, 2, 3, 4, 5);
        var semesters = structureService.listSemesters(orgId, structure.id(), null, null);
        assertThat(semesters).hasSize(10);
        assertThat(structureService.listSemesters(orgId, structure.id(), 3, null))
                .extracting(sem -> sem.semesterNumber()).containsExactly(5, 6);

        // Add integrated phases: B.Sc. (Y1-3, S1-6, exit allowed) and M.Sc. (Y4-5, S7-10)
        var phase1 = tx.execute(s -> structureService.addPhase(orgId, structure.id(), actor, corr,
                new CreatePhaseRequest(1, "B.Sc. Phase", bsc.id(), 1, 3, 1, 6, true)));
        var phase2 = tx.execute(s -> structureService.addPhase(orgId, structure.id(), actor, corr,
                new CreatePhaseRequest(2, "M.Sc. Phase", msc.id(), 4, 5, 7, 10, false)));
        assertThat(phase1.exitQualificationAllowed()).isTrue();
        assertThat(structureService.listSemesters(orgId, structure.id(), null, phase1.id())).hasSize(6);
        assertThat(structureService.listSemesters(orgId, structure.id(), null, phase2.id())).hasSize(4);

        // Reject overlapping phase
        assertThatThrownBy(() -> tx.execute(s -> structureService.addPhase(orgId, structure.id(), actor, corr,
                new CreatePhaseRequest(3, "Overlap", null, 3, 4, 6, 8, false))))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("overlaps");

        // Auto-generate 5 academic sessions starting 2026
        var generated = tx.execute(s -> structureService.generateSessions(orgId, actor, corr,
                new GenerateSessionsRequest(uni.id(), 2026, 7, 1, 5)));
        assertThat(generated).extracting(ses -> ses.sessionCode())
                .containsExactly("2026-2027", "2027-2028", "2028-2029", "2029-2030", "2030-2031");

        // Re-running generation is idempotent (creates 0 duplicates)
        var regenerated = tx.execute(s -> structureService.generateSessions(orgId, actor, corr,
                new GenerateSessionsRequest(uni.id(), 2026, 7, 1, 5)));
        assertThat(regenerated).isEmpty();

        // Set current session
        var current = tx.execute(s -> structureService.setCurrentSession(
                orgId, generated.getFirst().id(), actor, corr, generated.getFirst().version()));
        assertThat(current.isCurrent()).isTrue();
    }
}
