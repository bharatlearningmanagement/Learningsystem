package com.lms.exam.controller.academic;

import com.lms.exam.application.ActorContext;
import com.lms.exam.application.ApiException;
import com.lms.exam.service.questionbank.WordCountValidator;
import com.lms.exam.tenantmanagement.context.TenantAccessValidator;
import com.lms.exam.tenantmanagement.context.TenantContextHolder;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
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
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
@PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER', 'EXAMINER', 'EVALUATOR', 'DEPARTMENT_ADMIN', 'DEPARTMENT', 'FACULTY')")
public class QuestionPaperBlueprintController {
    private final JdbcTemplate jdbc;
    private final ActorContext actor;
    private final TenantAccessValidator tenantAccess;
    private final WordCountValidator wordCountValidator;

    public QuestionPaperBlueprintController(
            JdbcTemplate jdbc,
            ActorContext actor,
            TenantAccessValidator tenantAccess,
            WordCountValidator wordCountValidator) {
        this.jdbc = jdbc;
        this.actor = actor;
        this.tenantAccess = tenantAccess;
        this.wordCountValidator = wordCountValidator;
    }

    public record BlueprintSectionRequest(
            @NotBlank @Size(max = 120) String sectionName,
            @Min(1) int sequenceNo,
            @NotBlank String questionType,
            @Min(1) int questionQuantity,
            @Min(1) int requiredAnswerCount,
            @NotNull @DecimalMin("0.01") BigDecimal marksPerQuestion,
            Integer descriptiveWordLimit,
            boolean mandatory) {
    }

    public record CreateBlueprintRequest(
            UUID universityId,
            UUID examId,
            UUID academicSessionId,
            UUID programmeOfferingId,
            UUID semesterId,
            UUID subjectId,
            @NotBlank @Size(max = 60) String blueprintCode,
            @NotBlank @Size(max = 200) String title,
            @NotNull @DecimalMin("0.01") BigDecimal maximumMarks,
            @Min(1) int durationMinutes,
            List<@Valid BlueprintSectionRequest> sections) {
    }

    public record BlueprintSectionView(
            UUID id,
            String sectionName,
            int sequenceNo,
            String questionType,
            int questionQuantity,
            int requiredAnswerCount,
            BigDecimal marksPerQuestion,
            Integer descriptiveWordLimit,
            boolean mandatory,
            BigDecimal sectionTotalMarks) {
    }

    public record ApproveBlueprintRequest(@Size(max = 2000) String comment) {
    }

    public record BlueprintView(
            UUID id,
            UUID universityId,
            UUID examId,
            UUID subjectId,
            String blueprintCode,
            String title,
            int blueprintVersion,
            BigDecimal maximumMarks,
            BigDecimal totalAttemptableMarks,
            int durationMinutes,
            String status,
            UUID createdBy,
            UUID approvedBy,
            String approvalComment,
            Instant approvedAt,
            List<BlueprintSectionView> sections) {
    }

    public record DescriptiveAnswerRequest(
            @NotNull UUID attemptId,
            @NotNull UUID questionVersionId,
            @NotNull String answerHtml,
            Integer maxWordLimit) {
    }

    public record DescriptiveAnswerView(
            UUID id,
            UUID attemptId,
            UUID questionVersionId,
            String answerHtml,
            int wordCount,
            Integer maxWordLimit,
            Instant updatedAt) {
    }

    @GetMapping("/question-paper-blueprints")
    public List<BlueprintView> listBlueprints(
            @RequestParam(required = false) UUID universityId,
            @RequestParam(required = false) String status,
            JwtAuthenticationToken auth) {
        UUID effectiveUni = universityId != null ? universityId : TenantContextHolder.currentUniversityId();
        if (effectiveUni != null) {
            tenantAccess.requireUniversityMatch(effectiveUni);
        }
        StringBuilder sql = new StringBuilder("""
                SELECT * FROM question_paper_blueprints WHERE organisation_id = ?
                """);
        if (effectiveUni != null) {
            sql.append(" AND university_id = '").append(effectiveUni).append("'");
        }
        if (status != null && !status.isBlank()) {
            sql.append(" AND status = '").append(status.trim().toUpperCase().replace("'", "")).append("'");
        }
        sql.append(" ORDER BY created_at DESC");
        return jdbc.query(sql.toString(), this::mapBlueprint, actor.organisationId(auth));
    }

    @GetMapping("/question-paper-blueprints/{id}")
    public BlueprintView getBlueprint(@PathVariable UUID id, JwtAuthenticationToken auth) {
        return loadBlueprint(actor.organisationId(auth), id);
    }

    @PostMapping("/question-paper-blueprints")
    @Transactional
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<BlueprintView> createBlueprint(
            @Valid @RequestBody CreateBlueprintRequest request,
            JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        UUID actorId = actor.userId(auth);
        UUID uniId = request.universityId() != null ? request.universityId() : TenantContextHolder.currentUniversityId();
        if (uniId == null) {
            throw ApiException.badRequest("Active university context or universityId is required");
        }
        tenantAccess.requireUniversityMatch(uniId);

        BigDecimal totalAttemptable = BigDecimal.ZERO;
        if (request.sections() != null) {
            for (BlueprintSectionRequest sec : request.sections()) {
                if (sec.requiredAnswerCount() > sec.questionQuantity()) {
                    throw ApiException.badRequest("Required answer count cannot exceed question quantity in " + sec.sectionName());
                }
                BigDecimal secTotal = sec.marksPerQuestion().multiply(BigDecimal.valueOf(sec.requiredAnswerCount()));
                totalAttemptable = totalAttemptable.add(secTotal);
            }
        }
        if (totalAttemptable.compareTo(request.maximumMarks()) > 0) {
            throw ApiException.conflict(
                    "Cannot create blueprint. Maximum marks exceeded. Configured max: "
                            + request.maximumMarks() + ", section total: " + totalAttemptable);
        }

        UUID blueprintId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO question_paper_blueprints (
                    id, organisation_id, university_id, exam_id, academic_session_id,
                    programme_offering_id, semester_id, subject_id, blueprint_code,
                    title, blueprint_version, maximum_marks, duration_minutes, status, created_by
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 1, ?, ?, 'DRAFT', ?)
                """,
                blueprintId, orgId, uniId, request.examId(), request.academicSessionId(),
                request.programmeOfferingId(), request.semesterId(), request.subjectId(),
                request.blueprintCode().trim().toUpperCase(), request.title().trim(),
                request.maximumMarks(), request.durationMinutes(), actorId);

        if (request.sections() != null) {
            for (BlueprintSectionRequest sec : request.sections()) {
                BigDecimal secTotal = sec.marksPerQuestion().multiply(BigDecimal.valueOf(sec.requiredAnswerCount()));
                jdbc.update("""
                        INSERT INTO question_paper_blueprint_sections (
                            blueprint_id, section_name, sequence_no, question_type,
                            question_quantity, required_answer_count, marks_per_question,
                            descriptive_word_limit, mandatory, section_total_marks
                        ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                        """,
                        blueprintId, sec.sectionName().trim(), sec.sequenceNo(),
                        sec.questionType().trim().toUpperCase(), sec.questionQuantity(),
                        sec.requiredAnswerCount(), sec.marksPerQuestion(),
                        sec.descriptiveWordLimit(), sec.mandatory(), secTotal);
            }
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(loadBlueprint(orgId, blueprintId));
    }

    @PostMapping("/question-paper-blueprints/{id}/approve")
    @Transactional
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER')")
    public BlueprintView approveBlueprint(@PathVariable UUID id,
                                          @RequestBody(required = false) ApproveBlueprintRequest req,
                                          JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        BlueprintView bp = loadBlueprint(orgId, id);
        tenantAccess.requireUniversityMatch(bp.universityId());
        if ("APPROVED".equals(bp.status())) {
            throw ApiException.conflict("Blueprint is already approved and immutable");
        }
        if (bp.sections().isEmpty()) {
            throw ApiException.conflict("Blueprint must contain at least one section before approval");
        }
        if (bp.totalAttemptableMarks().compareTo(bp.maximumMarks()) != 0) {
            throw ApiException.conflict(
                    "Section attemptable marks (" + bp.totalAttemptableMarks()
                            + ") must equal examination maximum marks (" + bp.maximumMarks() + ") before approval");
        }
        String comment = (req == null || req.comment() == null || req.comment().isBlank())
                ? null : req.comment().trim();
        jdbc.update("""
                UPDATE question_paper_blueprints
                SET status = 'APPROVED', approved_by = ?, approved_at = ?, approval_comment = ?, version = version + 1
                WHERE id = ?
                """, actor.userId(auth), Timestamp.from(Instant.now()), comment, id);
        return loadBlueprint(orgId, id);
    }

    @PutMapping("/student/examinations/descriptive-answers")
    @Transactional
    @PreAuthorize("hasRole('CANDIDATE')")
    public DescriptiveAnswerView saveDescriptiveAnswer(
            @Valid @RequestBody DescriptiveAnswerRequest request,
            JwtAuthenticationToken auth) {
        int wordCount = wordCountValidator.validateWithinLimit(request.answerHtml(), request.maxWordLimit());
        UUID orgId = actor.organisationId(auth);
        UUID candidateId = actor.userId(auth);
        UUID uniId = TenantContextHolder.currentUniversityId();

        int updated = jdbc.update("""
                UPDATE student_descriptive_answers
                SET answer_html = ?, word_count = ?, max_word_limit = ?, version = version + 1
                WHERE attempt_id = ? AND question_version_id = ? AND candidate_id = ?
                """, request.answerHtml(), wordCount, request.maxWordLimit(),
                request.attemptId(), request.questionVersionId(), candidateId);

        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO student_descriptive_answers (
                        organisation_id, university_id, attempt_id, question_version_id,
                        candidate_id, answer_html, word_count, max_word_limit
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                    """, orgId, uniId, request.attemptId(), request.questionVersionId(),
                    candidateId, request.answerHtml(), wordCount, request.maxWordLimit());
        }

        return jdbc.queryForObject("""
                SELECT id, attempt_id, question_version_id, answer_html, word_count, max_word_limit, updated_at
                FROM student_descriptive_answers
                WHERE attempt_id = ? AND question_version_id = ? AND candidate_id = ?
                """, (rs, i) -> new DescriptiveAnswerView(
                rs.getObject("id", UUID.class),
                rs.getObject("attempt_id", UUID.class),
                rs.getObject("question_version_id", UUID.class),
                rs.getString("answer_html"),
                rs.getInt("word_count"),
                (Integer) rs.getObject("max_word_limit"),
                rs.getTimestamp("updated_at").toInstant()
        ), request.attemptId(), request.questionVersionId(), candidateId);
    }

    private BlueprintView loadBlueprint(UUID orgId, UUID id) {
        List<BlueprintView> rows = jdbc.query(
                "SELECT * FROM question_paper_blueprints WHERE organisation_id = ? AND id = ?",
                this::mapBlueprint, orgId, id);
        if (rows.isEmpty()) {
            throw ApiException.notFound("Question paper blueprint");
        }
        return rows.getFirst();
    }

    private BlueprintView mapBlueprint(ResultSet rs, int rowNum) throws SQLException {
        UUID bpId = rs.getObject("id", UUID.class);
        List<BlueprintSectionView> sections = jdbc.query("""
                SELECT * FROM question_paper_blueprint_sections
                WHERE blueprint_id = ?
                ORDER BY sequence_no ASC
                """, (sr, i) -> new BlueprintSectionView(
                sr.getObject("id", UUID.class),
                sr.getString("section_name"),
                sr.getInt("sequence_no"),
                sr.getString("question_type"),
                sr.getInt("question_quantity"),
                sr.getInt("required_answer_count"),
                sr.getBigDecimal("marks_per_question"),
                (Integer) sr.getObject("descriptive_word_limit"),
                sr.getBoolean("mandatory"),
                sr.getBigDecimal("section_total_marks")
        ), bpId);

        BigDecimal totalAttemptable = sections.stream()
                .map(BlueprintSectionView::sectionTotalMarks)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Timestamp approvedAt = rs.getTimestamp("approved_at");
        return new BlueprintView(
                bpId,
                rs.getObject("university_id", UUID.class),
                rs.getObject("exam_id", UUID.class),
                rs.getObject("subject_id", UUID.class),
                rs.getString("blueprint_code"),
                rs.getString("title"),
                rs.getInt("blueprint_version"),
                rs.getBigDecimal("maximum_marks"),
                totalAttemptable,
                rs.getInt("duration_minutes"),
                rs.getString("status"),
                rs.getObject("created_by", UUID.class),
                rs.getObject("approved_by", UUID.class),
                rs.getString("approval_comment"),
                approvedAt == null ? null : approvedAt.toInstant(),
                sections
        );
    }
}
