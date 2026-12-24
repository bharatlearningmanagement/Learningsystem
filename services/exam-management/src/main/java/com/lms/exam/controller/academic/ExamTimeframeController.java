package com.lms.exam.controller.academic;

import com.lms.exam.application.ActorContext;
import com.lms.exam.application.ApiException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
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
import org.springframework.web.bind.annotation.RestController;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/academic/exams/{examId}")
public class ExamTimeframeController {
    private final JdbcTemplate jdbc;
    private final ActorContext actor;

    public ExamTimeframeController(JdbcTemplate jdbc, ActorContext actor) {
        this.jdbc = jdbc;
        this.actor = actor;
    }

    public record TimeframeRequest(
            Instant registrationStartAt,
            Instant registrationEndAt,
            @NotNull Instant entryOpenAt,
            @NotNull Instant scheduledStartAt,
            @NotNull Instant scheduledEndAt,
            Instant lateEntryCutoffAt,
            @Min(1) @Max(1440) int durationMinutes,
            @NotNull Instant submissionDeadlineAt,
            @NotBlank @Size(max = 80) String timezone) {}

    public record TimeframeResponse(
            UUID examId,
            Instant registrationStartAt,
            Instant registrationEndAt,
            Instant entryOpenAt,
            Instant scheduledStartAt,
            Instant scheduledEndAt,
            Instant lateEntryCutoffAt,
            int durationMinutes,
            Instant submissionDeadlineAt,
            String timezone,
            Instant serverNow,
            long version) {}

    public record ExtraTimeRequest(
            @NotNull UUID candidateId,
            @Min(1) @Max(360) int extraMinutes,
            @NotBlank @Size(max = 1000) String reason) {}

    public record ExtraTimeResponse(
            UUID id,
            UUID examId,
            UUID candidateId,
            int extraMinutes,
            String reason,
            UUID approvedBy,
            Instant approvedAt) {}

    public record EntryCheckResponse(
            UUID examId,
            UUID candidateId,
            Instant serverNow,
            boolean canEnter,
            String reason,
            int effectiveDurationMinutes,
            int extraMinutesGranted,
            Instant effectiveDeadlineAt) {}

    @PutMapping("/timeframe")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    @Transactional
    public TimeframeResponse upsertTimeframe(@PathVariable UUID examId,
                                             @Valid @RequestBody TimeframeRequest req,
                                             JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        UUID userId = actor.userId(auth);
        validateExamExists(orgId, examId);
        try {
            ZoneId.of(req.timezone().trim());
        } catch (Exception ex) {
            throw ApiException.badRequest("Invalid IANA timezone identifier");
        }
        if (!req.scheduledEndAt().isAfter(req.scheduledStartAt())) {
            throw ApiException.badRequest("scheduledEndAt must be after scheduledStartAt");
        }
        if (req.entryOpenAt().isAfter(req.scheduledStartAt())) {
            throw ApiException.badRequest("entryOpenAt must not be after scheduledStartAt");
        }
        if (req.submissionDeadlineAt().isBefore(req.scheduledEndAt())) {
            throw ApiException.badRequest("submissionDeadlineAt must not be before scheduledEndAt");
        }
        if (req.lateEntryCutoffAt() != null
                && (req.lateEntryCutoffAt().isBefore(req.scheduledStartAt())
                || req.lateEntryCutoffAt().isAfter(req.scheduledEndAt()))) {
            throw ApiException.badRequest("lateEntryCutoffAt must be between scheduledStartAt and scheduledEndAt");
        }
        jdbc.update("""
                INSERT INTO exam_timeframes (
                    exam_id, organisation_id, registration_start_at, registration_end_at,
                    entry_open_at, scheduled_start_at, scheduled_end_at, late_entry_cutoff_at,
                    duration_minutes, submission_deadline_at, timezone, updated_by
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (exam_id) DO UPDATE SET
                    registration_start_at = EXCLUDED.registration_start_at,
                    registration_end_at = EXCLUDED.registration_end_at,
                    entry_open_at = EXCLUDED.entry_open_at,
                    scheduled_start_at = EXCLUDED.scheduled_start_at,
                    scheduled_end_at = EXCLUDED.scheduled_end_at,
                    late_entry_cutoff_at = EXCLUDED.late_entry_cutoff_at,
                    duration_minutes = EXCLUDED.duration_minutes,
                    submission_deadline_at = EXCLUDED.submission_deadline_at,
                    timezone = EXCLUDED.timezone,
                    updated_by = EXCLUDED.updated_by,
                    version = exam_timeframes.version + 1
                """, examId, orgId, ts(req.registrationStartAt()), ts(req.registrationEndAt()),
                ts(req.entryOpenAt()), ts(req.scheduledStartAt()), ts(req.scheduledEndAt()),
                ts(req.lateEntryCutoffAt()), req.durationMinutes(), ts(req.submissionDeadlineAt()),
                req.timezone().trim(), userId);
        return getTimeframe(examId, auth);
    }

    @GetMapping("/timeframe")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'EXAMINER', 'EVALUATOR', 'PROCTOR', 'INVIGILATOR', 'DEPARTMENT', 'DEPARTMENT_ADMIN', 'FACULTY', 'CANDIDATE', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public TimeframeResponse getTimeframe(@PathVariable UUID examId, JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        Instant now = Instant.now();
        List<TimeframeResponse> rows = jdbc.query("""
                SELECT * FROM exam_timeframes WHERE organisation_id = ? AND exam_id = ?
                """, (rs, row) -> new TimeframeResponse(
                rs.getObject("exam_id", UUID.class),
                inst(rs.getTimestamp("registration_start_at")),
                inst(rs.getTimestamp("registration_end_at")),
                inst(rs.getTimestamp("entry_open_at")),
                inst(rs.getTimestamp("scheduled_start_at")),
                inst(rs.getTimestamp("scheduled_end_at")),
                inst(rs.getTimestamp("late_entry_cutoff_at")),
                rs.getInt("duration_minutes"),
                inst(rs.getTimestamp("submission_deadline_at")),
                rs.getString("timezone"),
                now,
                rs.getLong("version")), orgId, examId);
        if (rows.isEmpty()) throw ApiException.notFound("Examination timeframe");
        return rows.getFirst();
    }

    @PostMapping("/extra-time")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    @Transactional
    public ResponseEntity<ExtraTimeResponse> grantExtraTime(@PathVariable UUID examId,
                                                            @Valid @RequestBody ExtraTimeRequest req,
                                                            JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        UUID userId = actor.userId(auth);
        validateExamExists(orgId, examId);
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO exam_extra_time_grants (id, organisation_id, exam_id, candidate_id, extra_minutes, reason, approved_by)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                ON CONFLICT (organisation_id, exam_id, candidate_id) DO UPDATE SET
                    extra_minutes = EXCLUDED.extra_minutes,
                    reason = EXCLUDED.reason,
                    approved_by = EXCLUDED.approved_by,
                    approved_at = CURRENT_TIMESTAMP
                """, id, orgId, examId, req.candidateId(), req.extraMinutes(), req.reason().trim(), userId);
        ExtraTimeResponse saved = jdbc.queryForObject("""
                SELECT * FROM exam_extra_time_grants WHERE organisation_id = ? AND exam_id = ? AND candidate_id = ?
                """, (rs, row) -> new ExtraTimeResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("exam_id", UUID.class),
                rs.getObject("candidate_id", UUID.class),
                rs.getInt("extra_minutes"),
                rs.getString("reason"),
                rs.getObject("approved_by", UUID.class),
                inst(rs.getTimestamp("approved_at"))), orgId, examId, req.candidateId());
        return ResponseEntity.status(HttpStatus.CREATED).body(saved);
    }

    @GetMapping("/entry-check")
    @PreAuthorize("hasAnyRole('CANDIDATE', 'ADMIN', 'SUPER_ADMIN', 'PROCTOR', 'INVIGILATOR', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public EntryCheckResponse checkEntry(@PathVariable UUID examId, JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        UUID candidateId = actor.userId(auth);
        TimeframeResponse tf = getTimeframe(examId, auth);
        Instant now = tf.serverNow();

        Integer extraMinutes = jdbc.query("""
                SELECT extra_minutes FROM exam_extra_time_grants
                WHERE organisation_id = ? AND exam_id = ? AND candidate_id = ?
                """, (rs, row) -> rs.getInt("extra_minutes"), orgId, examId, candidateId)
                .stream().findFirst().orElse(0);

        int effectiveDuration = tf.durationMinutes() + extraMinutes;
        Instant effectiveDeadline = tf.submissionDeadlineAt().plusSeconds(extraMinutes * 60L);

        if (now.isBefore(tf.entryOpenAt())) {
            return new EntryCheckResponse(examId, candidateId, now, false,
                    "Entry window has not opened yet", effectiveDuration, extraMinutes, effectiveDeadline);
        }
        Instant cutoff = tf.lateEntryCutoffAt() != null ? tf.lateEntryCutoffAt() : tf.scheduledEndAt();
        if (now.isAfter(cutoff)) {
            return new EntryCheckResponse(examId, candidateId, now, false,
                    "Entry window has closed", effectiveDuration, extraMinutes, effectiveDeadline);
        }
        return new EntryCheckResponse(examId, candidateId, now, true,
                "Entry permitted", effectiveDuration, extraMinutes, effectiveDeadline);
    }

    private void validateExamExists(UUID orgId, UUID examId) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM examinations WHERE organisation_id = ? AND id = ? AND deleted_at IS NULL)",
                Boolean.class, orgId, examId);
        if (!Boolean.TRUE.equals(exists)) throw ApiException.notFound("Examination");
    }

    private static Timestamp ts(Instant instant) { return instant == null ? null : Timestamp.from(instant); }
    private static Instant inst(Timestamp ts) { return ts == null ? null : ts.toInstant(); }
}
