package com.lms.exam.service.academic;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.exam.application.ApiException;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateDegreeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateDepartmentRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateOfferingRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateProgrammeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateProgrammeTypeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateSpecialisationRequest;
import com.lms.exam.bean.request.academic.UniversityRequests.CreateUniversityRequest;
import com.lms.exam.domain.academic.AcademicStatus;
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
class AcademicMasterServiceIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    private JdbcTemplate jdbc;
    private TransactionTemplate tx;
    private UniversityMasterService universityService;
    private AcademicMasterService academicService;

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
    }

    @Test
    void supportsIntegratedAndRegularOfferingsPreventsDuplicatesAndReusesSpecialisations() {
        UUID orgId = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        UUID corr = UUID.randomUUID();

        var uniA = tx.execute(s -> universityService.create(orgId, actor, corr, new CreateUniversityRequest(
                "UNI-A", "Alpha University", "AU", null, UniversityType.PUBLIC, 1980,
                null, null, null, null, null, null, null, null, null, null, null, null, "Asia/Kolkata", true)));
        var uniB = tx.execute(s -> universityService.create(orgId, actor, corr, new CreateUniversityRequest(
                "UNI-B", "Beta University", "BU", null, UniversityType.PRIVATE, 2005,
                null, null, null, null, null, null, null, null, null, null, null, null, "UTC", false)));

        var deptSci = tx.execute(s -> academicService.createDepartment(orgId, actor, corr,
                new CreateDepartmentRequest(uniA.id(), "SCI", "School of Sciences", null, null)));
        var deptOther = tx.execute(s -> academicService.createDepartment(orgId, actor, corr,
                new CreateDepartmentRequest(uniB.id(), "SCI", "Beta Sciences", null, null)));

        var regType = tx.execute(s -> academicService.createProgrammeType(orgId, actor, corr,
                new CreateProgrammeTypeRequest("REGULAR", "Regular Degree", null, false)));
        var intType = tx.execute(s -> academicService.createProgrammeType(orgId, actor, corr,
                new CreateProgrammeTypeRequest("INTEGRATED", "Integrated Dual Degree", null, true)));

        var bsc = tx.execute(s -> academicService.createDegree(orgId, actor, corr,
                new CreateDegreeRequest("BSC", "Bachelor of Science", DegreeLevel.UNDERGRADUATE, null)));
        var bscMsc = tx.execute(s -> academicService.createDegree(orgId, actor, corr,
                new CreateDegreeRequest("BSC-MSC", "Integrated B.Sc. + M.Sc.", DegreeLevel.INTEGRATED, null)));

        var progBsc = tx.execute(s -> academicService.createProgramme(orgId, actor, corr,
                new CreateProgrammeRequest(bsc.id(), regType.id(), "BSC-GEN", "B.Sc.", null)));
        var progInt = tx.execute(s -> academicService.createProgramme(orgId, actor, corr,
                new CreateProgrammeRequest(bscMsc.id(), intType.id(), "BSC-MSC-INT", "Integrated B.Sc. + M.Sc.", null)));

        // Reusable specialisation across both regular and integrated programmes
        var math = tx.execute(s -> academicService.createSpecialisation(orgId, actor, corr,
                new CreateSpecialisationRequest("MATH", "Mathematics", null)));

        var offering1 = tx.execute(s -> academicService.createOffering(orgId, actor, corr,
                new CreateOfferingRequest(uniA.id(), deptSci.id(), progBsc.id(), math.id(),
                        LocalDate.of(2026, 7, 1), null)));
        var offering2 = tx.execute(s -> academicService.createOffering(orgId, actor, corr,
                new CreateOfferingRequest(uniA.id(), deptSci.id(), progInt.id(), math.id(),
                        LocalDate.of(2026, 7, 1), null)));
        assertThat(offering1.isIntegrated()).isFalse();
        assertThat(offering2.isIntegrated()).isTrue();
        assertThat(offering2.specialisationId()).isEqualTo(math.id());

        // Cross-university department mismatch rejected
        assertThatThrownBy(() -> tx.execute(s -> academicService.createOffering(orgId, actor, corr,
                new CreateOfferingRequest(uniA.id(), deptOther.id(), progBsc.id(), math.id(), null, null))))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("selected university");

        // Duplicate active offering rejected (with specialisation)
        assertThatThrownBy(() -> tx.execute(s -> academicService.createOffering(orgId, actor, corr,
                new CreateOfferingRequest(uniA.id(), deptSci.id(), progBsc.id(), math.id(), null, null))))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("already exists");

        // Duplicate active offering rejected (with NULL specialisation)
        tx.execute(s -> academicService.createOffering(orgId, actor, corr,
                new CreateOfferingRequest(uniA.id(), deptSci.id(), progBsc.id(), null, null, null)));
        assertThatThrownBy(() -> tx.execute(s -> academicService.createOffering(orgId, actor, corr,
                new CreateOfferingRequest(uniA.id(), deptSci.id(), progBsc.id(), null, null, null))))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("already exists");

        // Dynamic cascade filter works
        var filtered = academicService.listOfferings(orgId, uniA.id(), deptSci.id(), bscMsc.id(), null, math.id(),
                AcademicStatus.ACTIVE, 0, 20);
        assertThat(filtered.getTotalElements()).isEqualTo(1);
        assertThat(filtered.getContent().getFirst().id()).isEqualTo(offering2.id());

        // Append-only audit log enforced
        Long auditCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM academic_master_audit_logs WHERE organisation_id = ?", Long.class, orgId);
        assertThat(auditCount).isGreaterThanOrEqualTo(10);
        assertThatThrownBy(() -> jdbc.update("DELETE FROM academic_master_audit_logs WHERE organisation_id = ?", orgId))
                .hasMessageContaining("append-only");
    }
}
