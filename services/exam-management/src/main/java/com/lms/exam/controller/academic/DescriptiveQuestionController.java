package com.lms.exam.controller.academic;

import com.lms.exam.application.ActorContext;
import com.lms.exam.application.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/academic/question-versions")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'DEPARTMENT', 'DEPARTMENT_ADMIN', 'FACULTY', 'EXAMINER', 'EVALUATOR', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
public class DescriptiveQuestionController {
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("pdf", "docx", "jpg", "jpeg", "png");
    private static final Set<String> DESCRIPTIVE_TYPES = Set.of(
            "MCQ", "MULTIPLE_SELECT", "TRUE_FALSE", "SHORT_ANSWER", "LONG_ANSWER",
            "DESCRIPTIVE", "NUMERICAL", "FILE_UPLOAD");

    private final JdbcTemplate jdbc;
    private final ActorContext actor;

    public DescriptiveQuestionController(JdbcTemplate jdbc, ActorContext actor) {
        this.jdbc = jdbc;
        this.actor = actor;
    }

    public record CreateDescriptiveQuestionRequest(
            @NotNull UUID subjectId,
            UUID programmeSubjectMappingId,
            @Size(max = 60) String questionCode,
            @NotBlank String questionType,
            @NotBlank @Pattern(regexp = "EASY|MEDIUM|HARD") String difficulty,
            @NotBlank String questionText,
            String description,
            @DecimalMin("0.01") BigDecimal maximumMarks,
            String expectedAnswer,
            String evaluationGuidelines) {}

    public record QuestionVersionSummary(
            UUID questionId,
            UUID versionId,
            String questionCode,
            UUID subjectId,
            UUID programmeSubjectMappingId,
            String questionType,
            String difficulty,
            String questionText,
            BigDecimal maximumMarks,
            String status) {}

    public record AttachmentMetadataRequest(
            @NotBlank @Size(max = 255) String storageKey,
            @NotBlank @Size(max = 255) String originalFilename,
            @NotBlank @Size(max = 100) String contentType,
            @NotBlank @Size(max = 10) String fileExtension,
            @Positive long sizeBytes,
            @NotBlank @Pattern(regexp = "^[0-9a-f]{64}$") String sha256Hash) {}

    public record AttachmentMetadataResponse(
            UUID id,
            UUID questionVersionId,
            String originalFilename,
            String contentType,
            String fileExtension,
            long sizeBytes,
            String sha256Hash,
            String scanStatus,
            Instant createdAt) {}

    @PostMapping("/descriptive")
    @Transactional
    public ResponseEntity<QuestionVersionSummary> createDescriptive(@Valid @RequestBody CreateDescriptiveQuestionRequest req,
                                                                    JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        UUID userId = actor.userId(auth);
        String type = req.questionType().trim().toUpperCase(Locale.ROOT);
        if (!DESCRIPTIVE_TYPES.contains(type)) {
            throw ApiException.badRequest("Unsupported question type: " + type);
        }
        UUID questionId = UUID.randomUUID();
        UUID versionId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO question_bank_questions (id, organisation_id, created_by)
                VALUES (?, ?, ?)
                """, questionId, orgId, userId);
        jdbc.update("""
                INSERT INTO question_bank_versions (
                    id, question_id, version_number, subject_id, difficulty, question_type,
                    question_text, status, created_by, question_code, programme_subject_mapping_id,
                    description, maximum_marks, expected_answer, evaluation_guidelines
                ) VALUES (?, ?, 1, ?, ?, ?, ?, 'DRAFT', ?, ?, ?, ?, ?, ?, ?)
                """, versionId, questionId, req.subjectId(), req.difficulty(), type,
                req.questionText().trim(), userId, trimOrNull(req.questionCode()),
                req.programmeSubjectMappingId(), trimOrNull(req.description()),
                req.maximumMarks(), trimOrNull(req.expectedAnswer()), trimOrNull(req.evaluationGuidelines()));
        return ResponseEntity.status(HttpStatus.CREATED).body(new QuestionVersionSummary(
                questionId, versionId, trimOrNull(req.questionCode()), req.subjectId(),
                req.programmeSubjectMappingId(), type, req.difficulty(), req.questionText().trim(),
                req.maximumMarks(), "DRAFT"));
    }

    @PostMapping("/{versionId}/attachments")
    @Transactional
    public ResponseEntity<AttachmentMetadataResponse> addAttachment(@PathVariable UUID versionId,
                                                                    @Valid @RequestBody AttachmentMetadataRequest req,
                                                                    JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        UUID userId = actor.userId(auth);
        String ext = req.fileExtension().trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_EXTENSIONS.contains(ext)) {
            throw ApiException.badRequest("Allowed attachment types are PDF, DOCX, JPG, JPEG, and PNG");
        }
        Boolean exists = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM question_bank_versions v
                    JOIN question_bank_questions q ON q.id = v.question_id
                    WHERE q.organisation_id = ? AND v.id = ?
                )
                """, Boolean.class, orgId, versionId);
        if (!Boolean.TRUE.equals(exists)) throw ApiException.notFound("Question version");

        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO question_attachments (
                    id, organisation_id, question_version_id, storage_key, original_filename,
                    content_type, file_extension, size_bytes, sha256_hash, scan_status, uploaded_by
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?)
                """, id, orgId, versionId, req.storageKey().trim(), req.originalFilename().trim(),
                req.contentType().trim(), ext, req.sizeBytes(), req.sha256Hash(), userId);

        AttachmentMetadataResponse saved = jdbc.queryForObject("""
                SELECT * FROM question_attachments WHERE id = ? AND organisation_id = ?
                """, (rs, row) -> mapAttachment(rs), id, orgId);
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @GetMapping("/{versionId}/attachments")
    public List<AttachmentMetadataResponse> listAttachments(@PathVariable UUID versionId,
                                                            JwtAuthenticationToken auth) {
        return jdbc.query("""
                SELECT * FROM question_attachments WHERE organisation_id = ? AND question_version_id = ?
                ORDER BY created_at ASC
                """, (rs, row) -> mapAttachment(rs), actor.organisationId(auth), versionId);
    }

    private AttachmentMetadataResponse mapAttachment(java.sql.ResultSet rs) throws java.sql.SQLException {
        Timestamp ts = rs.getTimestamp("created_at");
        return new AttachmentMetadataResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("question_version_id", UUID.class),
                rs.getString("original_filename"),
                rs.getString("content_type"),
                rs.getString("file_extension"),
                rs.getLong("size_bytes"),
                rs.getString("sha256_hash"),
                rs.getString("scan_status"),
                ts == null ? null : ts.toInstant());
    }

    private static String trimOrNull(String s) { return (s == null || s.isBlank()) ? null : s.trim(); }
}
