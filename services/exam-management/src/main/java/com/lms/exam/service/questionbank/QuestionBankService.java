package com.lms.exam.service.questionbank;


import com.lms.exam.config.DomainConfigurationProperties;
import com.lms.exam.application.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class QuestionBankService {
    private final JdbcTemplate jdbc;

    public QuestionBankService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record OptionInput(String text, boolean correct) {}
    public record Option(UUID id, int order, String text, boolean correct) {}
    public record Version(UUID questionId, UUID versionId, int versionNumber, UUID subjectId,
                          String difficulty, String questionType, String text, String status,
                          List<Option> options, String subjectName) {}
    public record SearchResult(UUID questionVersionId, UUID questionId, UUID subjectId,
                               String difficulty, String questionType, String text, String status,
                               String subjectName) {}

    public Version createWithSubjectName(UUID organisationId, UUID actorId, String subjectName,
                                        String difficulty, String type, String text,
                                        List<OptionInput> options) {
        validate(type, text, options);
        return create(organisationId, actorId, resolveSubject(organisationId, subjectName),
                difficulty, type, text, options);
    }

    public Version reviseWithSubjectName(UUID organisationId, UUID questionId, UUID actorId, String subjectName,
                                        String difficulty, String type, String text,
                                        List<OptionInput> options) {
        validate(type, text, options);
        return revise(organisationId, questionId, actorId, resolveSubject(organisationId, subjectName),
                difficulty, type, text, options);
    }

    private UUID resolveSubject(UUID organisationId, String subjectName) {
        if (subjectName == null || subjectName.isBlank() || subjectName.trim().length() > 150) {
            throw ApiException.badRequest("Subject name must contain 1 to 150 characters");
        }
        return jdbc.queryForObject("""
                INSERT INTO question_bank_subjects (id, organisation_id, name) VALUES (?, ?, ?)
                ON CONFLICT (organisation_id, (lower(name)))
                DO UPDATE SET name = question_bank_subjects.name
                RETURNING id
                """, UUID.class, UUID.randomUUID(), organisationId, subjectName.trim());
    }

    public Version create(UUID organisationId, UUID actorId, UUID subjectId, String difficulty,
                          String type, String text, List<OptionInput> options) {
        validate(type, text, options);
        UUID questionId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO question_bank_questions (id, organisation_id, created_by)
                VALUES (?, ?, ?)
                """, questionId, organisationId, actorId);
        return createVersion(questionId, 1, actorId, subjectId, difficulty, type, text, options);
    }

    public Version revise(UUID organisationId, UUID questionId, UUID actorId, UUID subjectId,
                          String difficulty, String type, String text, List<OptionInput> options) {
        validate(type, text, options);
        List<UUID> locked = jdbc.query("""
                SELECT id FROM question_bank_questions WHERE id = ? AND organisation_id = ? FOR UPDATE
                """, (rs, row) -> rs.getObject(1, UUID.class), questionId, organisationId);
        if (locked.isEmpty()) throw ApiException.notFound("Question");
        Integer number = jdbc.queryForObject("""
                SELECT COALESCE(MAX(version_number), 0) + 1 FROM question_bank_versions WHERE question_id = ?
                """, Integer.class, questionId);
        return createVersion(questionId, number, actorId, subjectId, difficulty, type, text, options);
    }

    public Version publish(UUID organisationId, UUID versionId, UUID actorId) {
        return publish(organisationId, versionId, actorId, null);
    }

    public Version publish(UUID organisationId, UUID versionId, UUID actorId, String comment) {
        Version version = find(organisationId, versionId, true);
        if (version.status().equals("PUBLISHED")) return version;
        validate(version.questionType(), version.text(), version.options().stream()
                .map(option -> new OptionInput(option.text(), option.correct())).toList());
        String trimmed = (comment == null || comment.isBlank()) ? null : comment.trim();
        jdbc.update("""
                UPDATE question_bank_versions SET status = 'PUBLISHED', published_by = ?,
                    published_at = CURRENT_TIMESTAMP, publish_comment = ? WHERE id = ?
                """, actorId, trimmed, versionId);
        return find(organisationId, versionId, false);
    }

    @Transactional(readOnly = true)
    public Version get(UUID organisationId, UUID versionId) {
        return find(organisationId, versionId, false);
    }

    @Transactional(readOnly = true)
    public boolean exists(UUID organisationId, UUID versionId) {
        return Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM question_bank_versions v
                JOIN question_bank_questions q ON q.id = v.question_id
                WHERE v.id = ? AND q.organisation_id = ?)
                """, Boolean.class, versionId, organisationId));
    }

    @Transactional(readOnly = true)
    public List<SearchResult> search(UUID organisationId, UUID subjectId, String difficulty,
                                     String type, int page, int size) {
        return search(organisationId, subjectId, difficulty, type, "PUBLISHED", page, size);
    }

    @Transactional(readOnly = true)
    public List<SearchResult> search(UUID organisationId, UUID subjectId, String difficulty,
                                     String type, String status, int page, int size) {
        return search(organisationId, subjectId, null, difficulty, type, status, page, size);
    }

    @Transactional(readOnly = true)
    public List<SearchResult> search(UUID organisationId, UUID subjectId, String subjectName,
                                     String difficulty, String type, String status, int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw ApiException.badRequest("Invalid pagination");
        if (!"DRAFT".equals(status) && !"PUBLISHED".equals(status)) {
            throw ApiException.badRequest("Unsupported question status");
        }
        if (type != null && !List.of("SINGLE_CHOICE", "MULTIPLE_CHOICE").contains(type)) {
            throw ApiException.badRequest("Unsupported question type");
        }
        return jdbc.query("""
                SELECT v.id, q.id, v.subject_id, v.difficulty, v.question_type, v.question_text, v.status, s.name
                FROM question_bank_versions v JOIN question_bank_questions q ON q.id = v.question_id
                LEFT JOIN question_bank_subjects s ON s.id = v.subject_id AND s.organisation_id = q.organisation_id
                WHERE q.organisation_id = ? AND v.status = ?
                  AND (CAST(? AS UUID) IS NULL OR v.subject_id = ?)
                  AND (CAST(? AS VARCHAR) IS NULL OR lower(s.name) = lower(?))
                  AND (CAST(? AS VARCHAR) IS NULL OR v.difficulty = ?)
                  AND (CAST(? AS VARCHAR) IS NULL OR v.question_type = ?)
                ORDER BY v.created_at DESC, v.id DESC LIMIT ? OFFSET ?
                """, (rs, row) -> new SearchResult(rs.getObject(1, UUID.class), rs.getObject(2, UUID.class),
                rs.getObject(3, UUID.class), DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.QUESTION_DIFFICULTY, rs.getString(4)), rs.getString(5),
                rs.getString(6), rs.getString(7), rs.getString(8)), organisationId, status, subjectId, subjectId,
                subjectName == null || subjectName.isBlank() ? null : subjectName.trim(),
                subjectName == null || subjectName.isBlank() ? null : subjectName.trim(),
                difficulty == null ? null : difficulty, difficulty == null ? null : difficulty,
                type, type, size, (long) page * size);
    }

    private Version createVersion(UUID questionId, int number, UUID actorId, UUID subjectId,
                                  String difficulty, String type, String text, List<OptionInput> options) {
        UUID versionId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO question_bank_versions
                    (id, question_id, version_number, subject_id, difficulty, question_type, question_text, status, created_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?)
                """, versionId, questionId, number, subjectId, difficulty, type, text.trim(), actorId);
        for (int i = 0; i < options.size(); i++) {
            OptionInput option = options.get(i);
            jdbc.update("""
                    INSERT INTO question_bank_options (id, version_id, option_order, option_text, is_correct)
                    VALUES (?, ?, ?, ?, ?)
                    """, UUID.randomUUID(), versionId, i + 1, option.text().trim(), option.correct());
        }
        UUID organisationId = jdbc.queryForObject(
                "SELECT organisation_id FROM question_bank_questions WHERE id = ?", UUID.class, questionId);
        return find(organisationId, versionId, false);
    }

    private Version find(UUID organisationId, UUID versionId, boolean lock) {
        String sql = """
                SELECT q.id, v.id, v.version_number, v.subject_id, v.difficulty,
                       v.question_type, v.question_text, v.status, s.name
                FROM question_bank_versions v JOIN question_bank_questions q ON q.id = v.question_id
                LEFT JOIN question_bank_subjects s ON s.id = v.subject_id AND s.organisation_id = q.organisation_id
                WHERE v.id = ? AND q.organisation_id = ?
                """ + (lock ? " FOR UPDATE OF v" : "");
        List<Version> versions = jdbc.query(sql, (rs, row) -> new Version(
                rs.getObject(1, UUID.class), rs.getObject(2, UUID.class), rs.getInt(3),
                rs.getObject(4, UUID.class), DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.QUESTION_DIFFICULTY, rs.getString(5)),
                rs.getString(6), rs.getString(7), rs.getString(8), List.of(), rs.getString(9)), versionId, organisationId);
        if (versions.isEmpty()) throw ApiException.notFound("Question version");
        Version version = versions.getFirst();
        List<Option> options = jdbc.query("""
                SELECT id, option_order, option_text, is_correct FROM question_bank_options
                WHERE version_id = ? ORDER BY option_order
                """, (rs, row) -> new Option(rs.getObject(1, UUID.class), rs.getInt(2),
                rs.getString(3), rs.getBoolean(4)), versionId);
        return new Version(version.questionId(), version.versionId(), version.versionNumber(), version.subjectId(),
                version.difficulty(), version.questionType(), version.text(), version.status(), options,
                version.subjectName());
    }

    private void validate(String type, String text, List<OptionInput> options) {
        if (type == null || !List.of("SINGLE_CHOICE", "MULTIPLE_CHOICE").contains(type)
                || text == null || text.isBlank()
                || options == null || options.size() < 2 || options.size() > 20
                || options.stream().anyMatch(option -> option == null || option.text() == null || option.text().isBlank())) {
            throw ApiException.badRequest("Question type, text and 2 to 20 non-empty options are required");
        }
        long correct = options.stream().filter(OptionInput::correct).count();
        if (correct == 0 || type.equals("SINGLE_CHOICE") && correct != 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "The question must have valid correct options");
        }
    }
}
