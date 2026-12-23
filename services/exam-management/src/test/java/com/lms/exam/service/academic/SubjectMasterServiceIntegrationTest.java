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
import com.lms.exam.bean.request.academic.SubjectRequests.CreateMappingRequest;
import com.lms.exam.bean.request.academic.SubjectRequests.CreateSubjectRequest;
import com.lms.exam.bean.request.academic.UniversityRequests.CreateUniversityRequest;
import com.lms.exam.domain.academic.AcademicPattern;
import com.lms.exam.domain.academic.AcademicStatus;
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
class SubjectMasterServiceIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    private TransactionTemplate tx;
    private UniversityMasterService universityService;
    private AcademicMasterService academicService;
    private AcademicStructureService structureService;
    private SubjectMasterService subjectService;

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
        JdbcTemplate jdbc = new JdbcTemplate(ds);
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        var mapper = new ObjectMapper().findAndRegisterModules();
        universityService = new UniversityMasterServiceImpl(jdbc, mapper);
        academicService = new AcademicMasterServiceImpl(jdbc, mapper);
        structureService = new AcademicStructureServiceImpl(jdbc, mapper);
        subjectService = new SubjectMasterServiceImpl(jdbc, mapper);
    }

    @Test
    void mapsSubjectsAcrossProgrammesEnforcesStructureIntegrityAndFiltersByPhase() {
        UUID orgId = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        UUID corr = UUID.randomUUID();

        var uni = tx.execute(s -> universityService.create(orgId, actor, corr, new CreateUniversityRequest(
                "SUB-UNI", "Subject University", "SU", null, UniversityType.PUBLIC, 1995,
                null, null, null, null, null, null, null, null, null, null, null, null, "UTC", true)));
        var dept = tx.execute(s -> academicService.createDepartment(orgId, actor, corr,
                new CreateDepartmentRequest(uni.id(), "MATH", "Mathematics", null, null)));
        var pType = tx.execute(s -> academicService.createProgrammeType(orgId, actor, corr,
                new CreateProgrammeTypeRequest("INT", "Integrated", null, true)));
        var bsc = tx.execute(s -> academicService.createDegree(orgId, actor, corr,
                new CreateDegreeRequest("BSC", "B.Sc.", DegreeLevel.UNDERGRADUATE, null)));
        var msc = tx.execute(s -> academicService.createDegree(orgId, actor, corr,
                new CreateDegreeRequest("MSC", "M.Sc.", DegreeLevel.POSTGRADUATE, null)));
        var prog1 = tx.execute(s -> academicService.createProgramme(orgId, actor, corr,
                new CreateProgrammeRequest(bsc.id(), pType.id(), "BSC-MSC", "Integrated B.Sc. + M.Sc.", null)));
        var prog2 = tx.execute(s -> academicService.createProgramme(orgId, actor, corr,
                new CreateProgrammeRequest(bsc.id(), pType.id(), "BSC-REG", "B.Sc.", null)));

        var off1 = tx.execute(s -> academicService.createOffering(orgId, actor, corr,
                new CreateOfferingRequest(uni.id(), dept.id(), prog1.id(), null, LocalDate.of(2026, 7, 1), null)));
        var off2 = tx.execute(s -> academicService.createOffering(orgId, actor, corr,
                new CreateOfferingRequest(uni.id(), dept.id(), prog2.id(), null, LocalDate.of(2026, 7, 1), null)));

        var st1 = tx.execute(s -> structureService.createStructure(orgId, actor, corr,
                new CreateStructureRequest(off1.id(), 5, 10, AcademicPattern.SEMESTER, null, null, true)));
        var st2 = tx.execute(s -> structureService.createStructure(orgId, actor, corr,
                new CreateStructureRequest(off2.id(), 3, 6, AcademicPattern.SEMESTER, null, null, true)));

        var phase1 = tx.execute(s -> structureService.addPhase(orgId, st1.id(), actor, corr,
                new CreatePhaseRequest(1, "B.Sc.", bsc.id(), 1, 3, 1, 6, true)));
        var phase2 = tx.execute(s -> structureService.addPhase(orgId, st1.id(), actor, corr,
                new CreatePhaseRequest(2, "M.Sc.", msc.id(), 4, 5, 7, 10, false)));

        var calc = tx.execute(s -> subjectService.createSubject(orgId, actor, corr,
                new CreateSubjectRequest(uni.id(), "math-101", "Calculus I", null, SubjectType.THEORY, new BigDecimal("4.00"))));
        var topology = tx.execute(s -> subjectService.createSubject(orgId, actor, corr,
                new CreateSubjectRequest(uni.id(), "math-701", "Algebraic Topology", null, SubjectType.THEORY, new BigDecimal("5.00"))));

        var st1Sem1 = structureService.listSemesters(orgId, st1.id(), 1, null).getFirst();
        var st1Sem7 = structureService.listSemesters(orgId, st1.id(), 4, null).getFirst();
        var st2Sem1 = structureService.listSemesters(orgId, st2.id(), 1, null).getFirst();

        // Map Calculus to BOTH structures
        var m1 = tx.execute(s -> subjectService.createMapping(orgId, actor, corr,
                new CreateMappingRequest(st1.id(), st1Sem1.id(), calc.id(), "INT-M101", null, true, null, null)));
        var m2 = tx.execute(s -> subjectService.createMapping(orgId, actor, corr,
                new CreateMappingRequest(st2.id(), st2Sem1.id(), calc.id(), null, new BigDecimal("3.00"), true, null, null)));
        tx.execute(s -> subjectService.createMapping(orgId, actor, corr,
                new CreateMappingRequest(st1.id(), st1Sem7.id(), topology.id(), null, null, false, null, null)));

        assertThat(m1.effectiveSubjectCode()).isEqualTo("INT-M101");
        assertThat(m1.credits()).isEqualByComparingTo("4.00");
        assertThat(m2.credits()).isEqualByComparingTo("3.00");

        // Cross-structure semester mismatch rejected
        assertThatThrownBy(() -> tx.execute(s -> subjectService.createMapping(orgId, actor, corr,
                new CreateMappingRequest(st1.id(), st2Sem1.id(), topology.id(), null, null, true, null, null))))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("selected programme structure");

        // Duplicate active mapping rejected
        assertThatThrownBy(() -> tx.execute(s -> subjectService.createMapping(orgId, actor, corr,
                new CreateMappingRequest(st1.id(), st1Sem1.id(), calc.id(), null, null, true, null, null))))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("already actively mapped");

        // Phase filtering
        assertThat(subjectService.listMappings(orgId, st1.id(), null, phase1.id(), null, null, AcademicStatus.ACTIVE, 0, 20)
                .getContent()).extracting(m -> m.subjectCode()).containsExactly("MATH-101");
        assertThat(subjectService.listMappings(orgId, st1.id(), null, phase2.id(), null, null, AcademicStatus.ACTIVE, 0, 20)
                .getContent()).extracting(m -> m.subjectCode()).containsExactly("MATH-701");

        // Deactivate preserves historical mapping
        var deactivated = tx.execute(s -> subjectService.setMappingStatus(
                orgId, m1.id(), actor, corr, m1.version(), AcademicStatus.INACTIVE));
        assertThat(deactivated.status()).isEqualTo(AcademicStatus.INACTIVE);
        assertThat(subjectService.getMapping(orgId, m1.id()).effectiveSubjectCode()).isEqualTo("INT-M101");
    }
}
