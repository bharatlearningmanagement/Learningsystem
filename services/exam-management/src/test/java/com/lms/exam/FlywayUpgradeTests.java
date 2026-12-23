package com.lms.exam;

import java.sql.DriverManager;
import java.util.UUID;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@Testcontainers
class FlywayUpgradeTests {
    @Container
    static final PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:17-alpine");

    @BeforeAll
    static void installExtension() throws Exception {
        try (var connection = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("CREATE EXTENSION IF NOT EXISTS btree_gist WITH SCHEMA public");
        }
    }

    @Test
    void upgradesDatabaseWithOriginalV1Checksum() throws Exception {
        Flyway v1 = Flyway.configure()
                .dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas("exam_management", "public")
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
                .schemas("exam_management", "public")
                .defaultSchema("exam_management")
                .load();
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(27);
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
                .startsWith(-236136126, 1902813918, -1673705080, -1024245270)
                .hasSize(28);
        assertThat(latest.info().applied())
                .filteredOn(migration -> migration.getVersion() != null
                        && migration.getVersion().getVersion().equals("7"))
                .extracting(migration -> migration.getChecksum())
                .containsExactly(16571262);
        try (var connection = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var seed = getClass().getResourceAsStream("/db/sample-data.sql")) {
            assertThat(seed).isNotNull();
            String sql = new String(seed.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8);
            statement.execute("SET search_path TO exam_management, public");
            statement.execute(sql);
            statement.execute(sql);
            try (var result = statement.executeQuery("""
                    SELECT count(*) FROM examinations WHERE exam_code = 'JAVA-2026-001'
                    """)) {
                assertThat(result.next()).isTrue();
                assertThat(result.getInt(1)).isEqualTo(1);
            }
        }
    }

    @Test
    void upgradesOriginalVersionFourteenWithoutLosingEnrollmentHistory() throws Exception {
        String schema = "exam_enrollment_upgrade";
        Flyway v14 = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas(schema, "public").defaultSchema(schema).target("14").load();
        v14.migrate();
        assertThat(v14.info().current().getChecksum()).isEqualTo(2036130634);
        UUID organisation = UUID.randomUUID();
        UUID student = UUID.randomUUID();
        UUID institution = UUID.randomUUID();
        UUID course = UUID.randomUUID();
        UUID enrollment = UUID.randomUUID();
        UUID audit = UUID.randomUUID();
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("SET search_path TO " + schema);
            statement.executeUpdate("""
                    INSERT INTO enrollment_institutions (id, organisation_id, name, created_by)
                    VALUES ('%s', '%s', 'College', '%s')
                    """.formatted(institution, organisation, student));
            statement.executeUpdate("""
                    INSERT INTO enrollment_courses (id, organisation_id, institution_id, name, created_by)
                    VALUES ('%s', '%s', '%s', 'Course', '%s')
                    """.formatted(course, organisation, institution, student));
            statement.executeUpdate("""
                    INSERT INTO student_enrollments (id, organisation_id, student_id, enrollment_number,
                        institution_id, course_id, academic_year, semester, status)
                    VALUES ('%s', '%s', '%s', 'ENR-TEST', '%s', '%s', '2026-2027', 1, 'DRAFT')
                    """.formatted(enrollment, organisation, student, institution, course));
            statement.executeUpdate("""
                    INSERT INTO enrollment_audit_logs (id, enrollment_id, organisation_id, student_id, actor_id,
                        action, new_status) VALUES ('%s', '%s', '%s', '%s', '%s', 'CREATED', 'DRAFT')
                    """.formatted(audit, enrollment, organisation, student, student));
        }

        Flyway latest = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas(schema, "public").defaultSchema(schema).load();
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(14);
        latest.validate();
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            try (var result = statement.executeQuery("""
                    SELECT action FROM %s.enrollment_audit_logs WHERE id = '%s'
                    """.formatted(schema, audit))) {
                assertThat(result.next()).isTrue();
                assertThat(result.getString(1)).isEqualTo("CREATED");
            }
            assertThatThrownBy(() -> statement.executeUpdate("""
                    DELETE FROM %s.enrollment_audit_logs WHERE id = '%s'
                    """.formatted(schema, audit)))
                    .isInstanceOf(java.sql.SQLException.class)
                    .hasMessageContaining("append-only");
        }
    }

    @Test
    void upgradesVersionFourWithoutLosingExistingAttemptData() throws Exception {
        String schema = "exam_upgrade_from_four";
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas(schema, "public").defaultSchema(schema).target("4").load().migrate();
        UUID categoryId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();
        UUID assignmentId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID snapshotId = UUID.randomUUID();
        UUID questionId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        try (var connection = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("SET search_path TO " + schema);
            statement.executeUpdate("""
                    INSERT INTO exam_categories (id, category_code, category_name)
                    VALUES ('%s', 'UPGRADE', 'Upgrade')
                    """.formatted(categoryId));
            statement.executeUpdate("""
                    INSERT INTO examinations (id, organisation_id, exam_code, exam_name, category_id,
                        exam_type, exam_mode, duration_minutes, created_by)
                    VALUES ('%s', '%s', 'UPGRADE', 'Upgrade', '%s', 'OBJECTIVE', 'ONLINE', 60, '%s')
                    """.formatted(examId, UUID.randomUUID(), categoryId, actorId));
            statement.executeUpdate("""
                    INSERT INTO exam_assignments (id, exam_id, candidate_id, assigned_by)
                    VALUES ('%s', '%s', '%s', '%s')
                    """.formatted(assignmentId, examId, candidateId, actorId));
            statement.executeUpdate("""
                    INSERT INTO exam_paper_snapshots (id, exam_id, version_no, content_hash, created_by)
                    VALUES ('%s', '%s', 1, 'pending', '%s')
                    """.formatted(snapshotId, examId, actorId));
            statement.executeUpdate("""
                    INSERT INTO exam_sections (id, exam_id, section_name, sequence_no)
                    VALUES ('%s', '%s', 'Upgrade section', 1)
                    """.formatted(sectionId, examId));
            statement.executeUpdate("""
                    INSERT INTO exam_paper_items
                        (snapshot_id, exam_id, section_id, question_version_id, question_sequence, marks)
                    VALUES ('%s', '%s', '%s', '%s', 1, 10)
                    """.formatted(snapshotId, examId, sectionId, questionId));
            statement.executeUpdate("""
                    UPDATE exam_paper_snapshots SET status = 'PUBLISHED', published_at = CURRENT_TIMESTAMP
                    WHERE id = '%s'
                    """.formatted(snapshotId));
            statement.executeUpdate("""
                    UPDATE examinations SET status = 'PUBLISHED', published_by = '%s',
                        published_at = CURRENT_TIMESTAMP, published_paper_snapshot_id = '%s'
                    WHERE id = '%s'
                    """.formatted(actorId, snapshotId, examId));
            statement.executeUpdate("""
                    INSERT INTO exam_attempts (id, assignment_id, exam_id, candidate_id, attempt_number,
                        answers, maximum_score, started_at, deadline_at)
                    VALUES ('%s', '%s', '%s', '%s', 1, '{"%s":"answer"}'::jsonb, 10,
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP + INTERVAL '1 hour')
                    """.formatted(attemptId, assignmentId, examId, candidateId, questionId));
        }

        Flyway versionSeven = Flyway.configure().dataSource(
                        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas(schema, "public").defaultSchema(schema).target("7").load();
        assertThat(versionSeven.migrate().migrationsExecuted).isEqualTo(3);
        assertThat(versionSeven.info().current().getChecksum()).isEqualTo(16571262);
        Flyway versionEight = Flyway.configure().dataSource(
                        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas(schema, "public").defaultSchema(schema).target("8").load();
        assertThat(versionEight.migrate().migrationsExecuted).isEqualTo(1);
        Flyway latest = Flyway.configure().dataSource(
                        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas(schema, "public").defaultSchema(schema).load();
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(20);
        latest.validate();
        try (var connection = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var result = statement.executeQuery("""
                     SELECT answers ->> '%s', marked_for_review = '[]'::jsonb,
                            current_question_version_id IS NULL, paper_snapshot_id,
                            to_regclass('exam_upgrade_from_four.exam_paper_revisions') IS NOT NULL,
                            EXISTS (SELECT 1 FROM pg_trigger
                                    WHERE tgname = 'trg_exam_attempt_snapshot_immutable'
                                      AND tgrelid = 'exam_upgrade_from_four.exam_attempts'::regclass)
                     FROM exam_upgrade_from_four.exam_attempts WHERE id = '%s'
                     """.formatted(questionId, attemptId))) {
            assertThat(result.next()).isTrue();
            assertThat(result.getString(1)).isEqualTo("answer");
            assertThat(result.getBoolean(2)).isTrue();
            assertThat(result.getBoolean(3)).isTrue();
            assertThat(result.getObject(4, UUID.class)).isEqualTo(snapshotId);
            assertThat(result.getBoolean(5)).isTrue();
            assertThat(result.getBoolean(6)).isTrue();
        }
    }

    @Test
    void upgradesVersionTenWithoutChangingExistingQuestionVersions() throws Exception {
        String schema = "exam_subject_upgrade";
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas(schema, "public").defaultSchema(schema).target("10").load().migrate();
        UUID question = UUID.randomUUID();
        UUID version = UUID.randomUUID();
        UUID subject = UUID.randomUUID();
        UUID actor = UUID.randomUUID();
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("SET search_path TO " + schema);
            statement.executeUpdate("""
                    INSERT INTO question_bank_questions (id, organisation_id, created_by)
                    VALUES ('%s', '%s', '%s')
                    """.formatted(question, UUID.randomUUID(), actor));
            statement.executeUpdate("""
                    INSERT INTO question_bank_versions (id, question_id, version_number, subject_id, difficulty,
                        question_type, question_text, status, created_by)
                    VALUES ('%s', '%s', 1, '%s', 'EASY', 'SINGLE_CHOICE', 'Preserve me', 'DRAFT', '%s')
                    """.formatted(version, question, subject, actor));
        }
        Flyway latest = Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas(schema, "public").defaultSchema(schema).load();
        assertThat(latest.migrate().migrationsExecuted).isEqualTo(18);
        latest.validate();
        try (var connection = DriverManager.getConnection(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var result = statement.executeQuery("""
                     SELECT subject_id, question_text FROM %s.question_bank_versions WHERE id = '%s'
                     """.formatted(schema, version))) {
            assertThat(result.next()).isTrue();
            assertThat(result.getObject(1, UUID.class)).isEqualTo(subject);
            assertThat(result.getString(2)).isEqualTo("Preserve me");
        }
    }

    @Test
    void refusesToGuessSnapshotWhenLegacyExamHasMultiplePublishedPapers() throws Exception {
        String schema = "exam_ambiguous_snapshot";
        Flyway.configure().dataSource(postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas(schema, "public").defaultSchema(schema).target("6").load().migrate();
        UUID examId = UUID.randomUUID();
        UUID categoryId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();
        UUID assignmentId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        UUID firstSnapshot = UUID.randomUUID();
        UUID secondSnapshot = UUID.randomUUID();
        try (var connection = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement()) {
            statement.execute("SET search_path TO " + schema);
            statement.executeUpdate("""
                    INSERT INTO exam_categories (id, category_code, category_name)
                    VALUES ('%s', 'AMBIGUOUS', 'Ambiguous')
                    """.formatted(categoryId));
            statement.executeUpdate("""
                    INSERT INTO examinations (id, organisation_id, exam_code, exam_name, category_id,
                        exam_type, exam_mode, duration_minutes, created_by)
                    VALUES ('%s', '%s', 'AMBIGUOUS', 'Ambiguous', '%s', 'OBJECTIVE', 'ONLINE', 60, '%s')
                    """.formatted(examId, UUID.randomUUID(), categoryId, actorId));
            statement.executeUpdate("""
                    INSERT INTO exam_paper_snapshots (id, exam_id, version_no, content_hash, created_by)
                    VALUES ('%s', '%s', 1, 'first', '%s'), ('%s', '%s', 2, 'second', '%s')
                    """.formatted(firstSnapshot, examId, actorId, secondSnapshot, examId, actorId));
            statement.executeUpdate("""
                    UPDATE exam_paper_snapshots SET status = 'PUBLISHED', published_at = CURRENT_TIMESTAMP
                    WHERE exam_id = '%s'
                    """.formatted(examId));
            statement.executeUpdate("""
                    UPDATE examinations SET status = 'PUBLISHED', published_by = '%s',
                        published_at = CURRENT_TIMESTAMP, published_paper_snapshot_id = '%s'
                    WHERE id = '%s'
                    """.formatted(actorId, secondSnapshot, examId));
            statement.executeUpdate("""
                    INSERT INTO exam_assignments (id, exam_id, candidate_id, assigned_by)
                    VALUES ('%s', '%s', '%s', '%s')
                    """.formatted(assignmentId, examId, candidateId, actorId));
            statement.executeUpdate("""
                    INSERT INTO exam_attempts (assignment_id, exam_id, candidate_id, attempt_number,
                        answers, maximum_score, started_at, deadline_at)
                    VALUES ('%s', '%s', '%s', 1, '{"preserved":"yes"}'::jsonb, 10,
                        CURRENT_TIMESTAMP, CURRENT_TIMESTAMP + INTERVAL '1 hour')
                    """.formatted(assignmentId, examId, candidateId));
        }
        Flyway latest = Flyway.configure().dataSource(
                        postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword())
                .schemas(schema, "public").defaultSchema(schema).load();
        assertThatThrownBy(latest::migrate).hasMessageContaining("Cannot safely determine paper snapshots");
        try (var connection = DriverManager.getConnection(
                postgres.getJdbcUrl(), postgres.getUsername(), postgres.getPassword());
             var statement = connection.createStatement();
             var result = statement.executeQuery("""
                     SELECT answers ->> 'preserved', paper_snapshot_id,
                            to_regclass('exam_ambiguous_snapshot.exam_paper_revisions') IS NULL
                     FROM exam_ambiguous_snapshot.exam_attempts
                     """)) {
            assertThat(result.next()).isTrue();
            assertThat(result.getString(1)).isEqualTo("yes");
            assertThat(result.getObject(2, UUID.class)).isEqualTo(secondSnapshot);
            assertThat(result.getBoolean(3)).isTrue();
        }
    }
}
