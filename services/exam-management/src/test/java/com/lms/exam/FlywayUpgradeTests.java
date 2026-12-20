package com.lms.exam;

import java.sql.DriverManager;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
class FlywayUpgradeTests {

    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @Test
    void upgradesDatabaseWithOriginalV1Checksum() throws Exception {
        Flyway v1 = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas("exam_management")
                .defaultSchema("exam_management")
                .target("1")
                .load();
        v1.migrate();

        try (var connection = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var result = statement.executeQuery(
                     "SELECT checksum FROM exam_management.flyway_schema_history WHERE version = '1'")) {
            assertThat(result.next()).isTrue();
            assertThat(result.getInt(1)).isEqualTo(-236136126);
        }

        Flyway latest = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas("exam_management")
                .defaultSchema("exam_management")
                .load();
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(3);
        latest.validate();

        try (var connection = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var result = statement.executeQuery("""
                     SELECT to_regclass('exam_management.exam_attempts') IS NOT NULL,
                            to_regclass('exam_management.exam_proctor_events') IS NOT NULL,
                            to_regclass('exam_management.uq_exam_section_rules_section') IS NOT NULL,
                            to_regclass('exam_management.idx_exam_section_rules_section') IS NOT NULL,
                            EXISTS (SELECT 1 FROM information_schema.columns
                                    WHERE table_schema = 'exam_management'
                                      AND table_name = 'examinations'
                                      AND column_name = 'results_published_at')
                     """)) {
            assertThat(result.next()).isTrue();
            for (int column = 1; column <= 5; column++) {
                assertThat(result.getBoolean(column)).isTrue();
            }
        }

        assertThat(latest.info().applied())
                .filteredOn(migration -> migration.getVersion() != null)
                .extracting(migration -> migration.getChecksum())
                .containsExactly(-236136126, 1902813918, -1673705080, -1024245270);
    }
}
