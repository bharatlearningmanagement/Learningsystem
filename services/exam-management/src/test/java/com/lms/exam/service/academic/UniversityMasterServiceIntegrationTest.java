package com.lms.exam.service.academic;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.exam.application.ApiException;
import com.lms.exam.bean.request.academic.UniversityRequests.CreateUniversityRequest;
import com.lms.exam.bean.request.academic.UniversityRequests.UpdateBrandingRequest;
import com.lms.exam.bean.request.academic.UniversityRequests.UpdateUniversityRequest;
import com.lms.exam.domain.academic.UniversityStatus;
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
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
class UniversityMasterServiceIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    private JdbcTemplate jdbc;
    private TransactionTemplate tx;
    private UniversityMasterService service;

    @BeforeAll
    static void migrate() throws Exception {
        try (var connection = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("CREATE EXTENSION IF NOT EXISTS btree_gist WITH SCHEMA public");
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
        var ds = new SingleConnectionDataSource(postgres.getJdbcUrl(), postgres.getUsername(),
                postgres.getPassword(), true);
        ds.setSchema("exam_management");
        jdbc = new JdbcTemplate(ds);
        tx = new TransactionTemplate(new DataSourceTransactionManager(ds));
        service = new UniversityMasterServiceImpl(jdbc, new ObjectMapper().findAndRegisterModules());
    }

    @Test
    void managesUniversityLifecycleDefaultSwappingBrandingAndTenantIsolation() {
        UUID orgA = UUID.randomUUID();
        UUID orgB = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        UUID correlationId = UUID.randomUUID();

        var first = tx.execute(s -> service.create(orgA, actor, correlationId, new CreateUniversityRequest(
                "uni-001", "National Tech University", "NTU", "National Tech University Trust",
                UniversityType.PUBLIC, 1965, "NAAC", "A++", "REG-100", "https://ntu.edu.example",
                "registrar@ntu.edu.example", "+91-11-12345678", "Sector 1", null, "New Delhi", "Delhi",
                "110001", "India", "Asia/Kolkata", false)));

        assertThat(first).isNotNull();
        assertThat(first.code()).isEqualTo("UNI-001");
        assertThat(first.isDefault()).isTrue();
        assertThat(first.status()).isEqualTo(UniversityStatus.ACTIVE);

        // Case-insensitive duplicate code rejected inside same org
        assertThatThrownBy(() -> tx.execute(s -> service.create(orgA, actor, correlationId,
                new CreateUniversityRequest("UNI-001", "Duplicate", null, null, UniversityType.PRIVATE,
                        null, null, null, null, null, null, null, null, null, null, null, null, null,
                        "UTC", false))))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("already exists");

        // Same code allowed in another organisation
        var orgBUni = tx.execute(s -> service.create(orgB, actor, correlationId,
                new CreateUniversityRequest("uni-001", "Other Org University", "OOU", null,
                        UniversityType.STATE, 1990, null, null, null, null, null, null, null, null,
                        null, null, null, null, "UTC", false)));
        assertThat(orgBUni).isNotNull();
        assertThatThrownBy(() -> service.get(orgA, orgBUni.id()))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("not found");

        // Update with stale version rejected
        assertThatThrownBy(() -> tx.execute(s -> service.update(orgA, first.id(), actor, correlationId,
                new UpdateUniversityRequest(99L, "UNI-001", "Stale", null, null,
                        UniversityType.PUBLIC, 1965, null, null, null, null, null, null, null, null,
                        null, null, null, null, "Asia/Kolkata"))))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("changed");

        // Cannot deactivate default university
        assertThatThrownBy(() -> tx.execute(s -> service.changeStatus(
                orgA, first.id(), actor, correlationId, first.version(), UniversityStatus.INACTIVE)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("default");

        // Create second university as default -> swaps atomically
        var second = tx.execute(s -> service.create(orgA, actor, correlationId, new CreateUniversityRequest(
                "uni-002", "City Science University", "CSU", null, UniversityType.AUTONOMOUS,
                2010, "NAAC", "A", null, "https://csu.edu.example", "info@csu.edu.example",
                null, null, null, "Bengaluru", "Karnataka", "560001", "India", "Asia/Kolkata", true)));
        assertThat(second).isNotNull();
        assertThat(second.isDefault()).isTrue();
        assertThat(service.get(orgA, first.id()).isDefault()).isFalse();

        // Can now deactivate first university
        var deactivated = tx.execute(s -> service.changeStatus(
                orgA, first.id(), actor, correlationId, service.get(orgA, first.id()).version(),
                UniversityStatus.INACTIVE));
        assertThat(deactivated.status()).isEqualTo(UniversityStatus.INACTIVE);

        // Reject unsafe URL in branding
        var initialBranding = service.getBranding(orgA, second.id());
        assertThatThrownBy(() -> tx.execute(s -> service.updateBranding(orgA, second.id(), actor, correlationId,
                new UpdateBrandingRequest(initialBranding.version(), "CSU", "Excellence",
                        "javascript:alert(1)", null, null, null, "#1E3A5F", "#0F766E", "#D97706",
                        null, null, null, null, null, null, null, null))))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("http(s)");

        // Valid branding update reflected in active-branding
        var updatedBranding = tx.execute(s -> service.updateBranding(orgA, second.id(), actor, correlationId,
                new UpdateBrandingRequest(initialBranding.version(), "City Science University",
                        "Controller of Examinations", "https://csu.edu.example/logo.png",
                        "https://csu.edu.example/banner.png",
                        "https://csu.edu.example/emblem.png", "/favicon.ico",
                        "#123456", "#0f766e", "#f59e0b",
                        "City Science University — Official Examination Portal",
                        "System generated document", "Carry valid photo ID", "Subject to verification",
                        "Dr. A. Sharma", "Controller of Examinations", "coe@csu.edu.example", "+91-80-99999999")));
        assertThat(updatedBranding.bannerUrl()).isEqualTo("https://csu.edu.example/banner.png");
        assertThat(updatedBranding.primaryColor()).isEqualTo("#123456");
        assertThat(updatedBranding.secondaryColor()).isEqualTo("#0F766E");
        assertThat(updatedBranding.accentColor()).isEqualTo("#F59E0B");

        var active = service.getActiveBranding(orgA);
        assertThat(active).isPresent();
        assertThat(active.get().universityId()).isEqualTo(second.id());
        assertThat(active.get().branding().displayTitle()).isEqualTo("City Science University");

        // Audit logs recorded and append-only
        var audits = service.auditLogs(orgA, second.id(), 0, 20);
        assertThat(audits.getTotalElements()).isEqualTo(2);
        assertThat(audits.getContent().getFirst().action()).isEqualTo("BRANDING_UPDATED");
        UUID auditId = audits.getContent().getFirst().id();
        assertThatThrownBy(() -> jdbc.update("DELETE FROM university_audit_logs WHERE id = ?", auditId))
                .hasMessageContaining("append-only");
    }
}
