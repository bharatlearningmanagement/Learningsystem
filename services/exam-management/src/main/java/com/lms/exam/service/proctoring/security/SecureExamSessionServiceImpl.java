package com.lms.exam.service.proctoring.security;


import com.lms.exam.util.JdbcValueUtils;
import com.lms.exam.application.ApiException;
import com.lms.exam.service.proctoring.configuration.ExamEntryValidationService;
import com.lms.exam.service.proctoring.configuration.ProctoringPolicyService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional
public class SecureExamSessionServiceImpl implements SecureExamSessionService {
    private final JdbcTemplate jdbc;
    private final ExamEntryValidationService entryValidation;
    private final ProctoringPolicyService policyService;

    public SecureExamSessionServiceImpl(
            JdbcTemplate jdbc,
            ExamEntryValidationService entryValidation,
            ProctoringPolicyService policyService) {
        this.jdbc = jdbc;
        this.entryValidation = entryValidation;
        this.policyService = policyService;
    }

    @Override
    public SecuritySessionView startOrGet(UUID organisationId, UUID examId, UUID studentId) {
        List<SecuritySessionView> existing = jdbc.query("""
                SELECT * FROM exam_security_sessions
                WHERE organisation_id = ? AND exam_id = ? AND student_id = ?
                """, this::mapSession, organisationId, examId, studentId);
        if (!existing.isEmpty()) {
            return existing.getFirst();
        }

        UUID universityId = lookupExamUniversityId(organisationId, examId);
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO exam_security_sessions (
                    id, organisation_id, university_id, exam_id, student_id, status, created_by
                ) VALUES (?, ?, ?, ?, ?, 'SECURITY_VERIFICATION', ?)
                """, id, organisationId, universityId, examId, studentId, studentId);

        writeAudit(organisationId, universityId, examId, null, id, studentId,
                studentId, "CANDIDATE", "SECURITY_SESSION_STARTED", "LOW",
                "Student initiated pre-exam security verification");
        return getById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public SecuritySessionView getStatus(UUID organisationId, UUID examId, UUID studentId) {
        List<SecuritySessionView> existing = jdbc.query("""
                SELECT * FROM exam_security_sessions
                WHERE organisation_id = ? AND exam_id = ? AND student_id = ?
                """, this::mapSession, organisationId, examId, studentId);
        if (existing.isEmpty()) {
            throw ApiException.notFound("Security verification session");
        }
        return existing.getFirst();
    }

    @Override
    public SecuritySessionView verifyReadiness(UUID organisationId, UUID examId, UUID studentId) {
        SecuritySessionView session = startOrGet(organisationId, examId, studentId);
        if (session.status() == SecuritySessionStatus.TERMINATED) {
            throw ApiException.forbidden("This examination attempt has been terminated");
        }

        ProctoringPolicyService.ProctoringPolicy policy = policyService.getPolicy(organisationId, examId);
        ExamEntryValidationService.EntryValidationResult validation =
                entryValidation.validateEntry(organisationId, examId, studentId);

        boolean eligibilityOk = validation.academicEligibility().assigned()
                && validation.academicEligibility().examPublished();
        boolean scheduleOk = validation.academicEligibility().scheduleActive();
        boolean admitCardOk = !policy.admitCardRequired() || validation.preExamReadiness().admitCardSatisfied();
        boolean roomOk = !policy.roomInspectionRequired() || validation.preExamReadiness().roomInspectionSatisfied();
        boolean webcamOk = !policy.webcamRequired() || validation.preExamReadiness().deviceCheckSatisfied();
        boolean micOk = !policy.microphoneRequired() || validation.preExamReadiness().deviceCheckSatisfied();
        boolean screenShareOk = !policy.screenShareRequired() || session.screenShareActive();
        boolean monitoringOk = validation.preExamReadiness().deviceCheckSatisfied();

        boolean allPassed = validation.allowedToStart() && screenShareOk;
        SecuritySessionStatus nextStatus = session.status() == SecuritySessionStatus.LOCKED
                ? SecuritySessionStatus.LOCKED
                : (allPassed ? SecuritySessionStatus.READY : SecuritySessionStatus.SECURITY_VERIFICATION);

        jdbc.update("""
                UPDATE exam_security_sessions
                SET eligibility_verified = ?,
                    schedule_verified = ?,
                    admit_card_verified = ?,
                    webcam_verified = ?,
                    microphone_verified = ?,
                    room_inspection_verified = ?,
                    screen_share_verified = ?,
                    monitoring_ready = ?,
                    status = ?,
                    verified_at = CASE WHEN ? = 'READY' THEN COALESCE(verified_at, ?) ELSE verified_at END,
                    version = version + 1
                WHERE id = ?
                """,
                eligibilityOk, scheduleOk, admitCardOk, webcamOk, micOk,
                roomOk, screenShareOk, monitoringOk, nextStatus.name(),
                nextStatus.name(), Timestamp.from(Instant.now()), session.id());

        return getById(session.id());
    }

    @Override
    public ScreenShareSessionView startScreenShare(
            UUID organisationId, UUID examId, UUID studentId, String displaySurface) {
        SecuritySessionView session = startOrGet(organisationId, examId, studentId);
        if (session.status() == SecuritySessionStatus.TERMINATED) {
            throw ApiException.forbidden("Cannot start screen sharing on a terminated examination");
        }
        String surface = displaySurface == null || displaySurface.isBlank() ? "monitor" : displaySurface.trim();
        UUID id = UUID.randomUUID();

        jdbc.update("""
                INSERT INTO exam_screen_share_sessions (
                    id, organisation_id, security_session_id, exam_id, attempt_id, student_id, display_surface, status
                ) VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE')
                """, id, organisationId, session.id(), examId, session.attemptId(), studentId, surface);

        jdbc.update("""
                UPDATE exam_security_sessions
                SET screen_share_active = TRUE, screen_share_verified = TRUE, version = version + 1
                WHERE id = ?
                """, session.id());

        writeAudit(organisationId, session.universityId(), examId, session.attemptId(), session.id(), studentId,
                studentId, "CANDIDATE", "SCREEN_SHARE_STARTED", "LOW",
                "Screen sharing started (surface: " + surface + ")");

        return jdbc.queryForObject("SELECT * FROM exam_screen_share_sessions WHERE id = ?", this::mapScreenShare, id);
    }

    @Override
    public SecuritySessionView recordScreenShareEvent(
            UUID organisationId, UUID examId, UUID studentId, UUID screenShareSessionId,
            ScreenShareEvent event, String reason) {
        SecuritySessionView session = getStatus(organisationId, examId, studentId);
        Instant now = Instant.now();
        String safeReason = reason == null || reason.isBlank() ? "Screen sharing " + event.name() : reason.trim();

        jdbc.update("""
                UPDATE exam_screen_share_sessions
                SET status = ?, ended_at = ?, ended_reason = ?, version = version + 1
                WHERE id = ? AND security_session_id = ? AND student_id = ?
                """, event.name(), Timestamp.from(now), safeReason, screenShareSessionId, session.id(), studentId);

        if (event == ScreenShareEvent.STOPPED || event == ScreenShareEvent.INTERRUPTED
                || event == ScreenShareEvent.SOURCE_CHANGED) {
            // Security Rule: Immediately lock the session & preserve already saved answers.
            jdbc.update("""
                    UPDATE exam_security_sessions
                    SET screen_share_active = FALSE,
                        status = CASE WHEN status = 'TERMINATED' THEN status ELSE 'LOCKED' END,
                        locked_reason = ?,
                        locked_at = ?,
                        violation_count = violation_count + 1,
                        version = version + 1
                    WHERE id = ?
                    """, safeReason, Timestamp.from(now), session.id());

            writeAudit(organisationId, session.universityId(), examId, session.attemptId(), session.id(), studentId,
                    studentId, "CANDIDATE", "SCREEN_SHARE_" + event.name(), "CRITICAL", safeReason);
        } else {
            jdbc.update("""
                    UPDATE exam_security_sessions SET screen_share_active = FALSE, version = version + 1 WHERE id = ?
                    """, session.id());
        }

        return getById(session.id());
    }

    @Override
    public SecuritySessionView warnStudent(
            UUID organisationId, UUID attemptId, UUID actorId, String actorRole, String message) {
        SecuritySessionView session = getOrCreateForAttempt(organisationId, attemptId);
        jdbc.update("""
                UPDATE exam_security_sessions
                SET warning_count = warning_count + 1, version = version + 1
                WHERE id = ?
                """, session.id());
        writeAudit(organisationId, session.universityId(), session.examId(), attemptId, session.id(),
                session.studentId(), actorId, actorRole, "PROCTOR_WARNING", "MEDIUM", message);
        return getById(session.id());
    }

    @Override
    public SecuritySessionView lockAttempt(
            UUID organisationId, UUID attemptId, UUID actorId, String actorRole, String reason) {
        SecuritySessionView session = getOrCreateForAttempt(organisationId, attemptId);
        if (session.status() == SecuritySessionStatus.TERMINATED) {
            return session;
        }
        String safeReason = reason == null || reason.isBlank() ? "Locked by proctor" : reason.trim();
        jdbc.update("""
                UPDATE exam_security_sessions
                SET status = 'LOCKED', locked_reason = ?, locked_at = ?, version = version + 1
                WHERE id = ?
                """, safeReason, Timestamp.from(Instant.now()), session.id());
        writeAudit(organisationId, session.universityId(), session.examId(), attemptId, session.id(),
                session.studentId(), actorId, actorRole, "ATTEMPT_LOCKED", "HIGH", safeReason);
        return getById(session.id());
    }

    @Override
    public SecuritySessionView unlockAttempt(
            UUID organisationId, UUID attemptId, UUID actorId, String actorRole, String notes) {
        SecuritySessionView session = getOrCreateForAttempt(organisationId, attemptId);
        if (session.status() == SecuritySessionStatus.TERMINATED) {
            throw ApiException.conflict("Terminated attempts cannot be unlocked");
        }
        jdbc.update("""
                UPDATE exam_security_sessions
                SET status = 'IN_PROGRESS', locked_reason = NULL, locked_at = NULL, version = version + 1
                WHERE id = ?
                """, session.id());
        writeAudit(organisationId, session.universityId(), session.examId(), attemptId, session.id(),
                session.studentId(), actorId, actorRole, "ATTEMPT_UNLOCKED", "LOW",
                notes == null || notes.isBlank() ? "Reconnection approved by proctor" : notes.trim());
        return getById(session.id());
    }

    @Override
    public TerminationRecordView terminateAttempt(
            UUID organisationId, UUID attemptId, UUID actorId, String actorRole,
            TerminationTrigger trigger, String reason) {
        // Idempotent: if already terminated, return existing record.
        List<TerminationRecordView> existing = jdbc.query("""
                SELECT * FROM exam_termination_records WHERE attempt_id = ?
                """, this::mapTermination, attemptId);
        if (!existing.isEmpty()) {
            return existing.getFirst();
        }

        SecuritySessionView session = getOrCreateForAttempt(organisationId, attemptId);
        String safeReason = reason == null || reason.isBlank() ? "Terminated due to " + trigger.name() : reason.trim();
        int preservedAnswers = countSavedAnswers(attemptId);
        UUID id = UUID.randomUUID();
        Instant now = Instant.now();

        jdbc.update("""
                INSERT INTO exam_termination_records (
                    id, organisation_id, university_id, exam_id, attempt_id, security_session_id,
                    student_id, trigger_type, reason, answers_preserved_count, terminated_by, terminated_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id, organisationId, session.universityId(), session.examId(), attemptId, session.id(),
                session.studentId(), trigger.name(), safeReason, preservedAnswers, actorId, Timestamp.from(now));

        jdbc.update("""
                UPDATE exam_security_sessions
                SET status = 'TERMINATED', screen_share_active = FALSE,
                    locked_reason = ?, ended_at = ?, version = version + 1
                WHERE id = ?
                """, safeReason, Timestamp.from(now), session.id());

        // Close active screen-share sessions cleanly.
        jdbc.update("""
                UPDATE exam_screen_share_sessions
                SET status = 'CLOSED', ended_at = ?, ended_reason = 'Attempt terminated', version = version + 1
                WHERE security_session_id = ? AND status = 'ACTIVE'
                """, Timestamp.from(now), session.id());

        // Mark exam_attempts expired so existing submission guard blocks further edits.
        jdbc.update("""
                UPDATE exam_attempts
                SET status = 'EXPIRED', submitted_at = COALESCE(submitted_at, ?), updated_at = ?
                WHERE id = ? AND status = 'IN_PROGRESS'
                """, Timestamp.from(now), Timestamp.from(now), attemptId);

        writeAudit(organisationId, session.universityId(), session.examId(), attemptId, session.id(),
                session.studentId(), actorId, actorRole, "ATTEMPT_TERMINATED", "CRITICAL", safeReason);

        return jdbc.queryForObject("SELECT * FROM exam_termination_records WHERE id = ?", this::mapTermination, id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SecurityAuditEntry> auditHistory(UUID organisationId, UUID examId, int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 200);
        return jdbc.query("""
                SELECT id, exam_id, attempt_id, student_id, actor_id, actor_role,
                       event_type, severity, details, occurred_at
                FROM exam_security_audit_logs
                WHERE organisation_id = ? AND exam_id = ?
                ORDER BY occurred_at DESC
                LIMIT ?
                """, (rs, i) -> new SecurityAuditEntry(
                rs.getObject("id", UUID.class),
                rs.getObject("exam_id", UUID.class),
                rs.getObject("attempt_id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getObject("actor_id", UUID.class),
                rs.getString("actor_role"),
                rs.getString("event_type"),
                rs.getString("severity"),
                rs.getString("details"),
                JdbcValueUtils.toInstant(rs.getTimestamp("occurred_at"))
        ), organisationId, examId, safeLimit);
    }

    private SecuritySessionView getOrCreateForAttempt(UUID organisationId, UUID attemptId) {
        List<Map<String, Object>> attempts = jdbc.queryForList("""
                SELECT exam_id, candidate_id FROM exam_attempts WHERE id = ? AND organisation_id = ?
                """, attemptId, organisationId);
        if (attempts.isEmpty()) {
            throw ApiException.notFound("Examination attempt");
        }
        UUID examId = (UUID) attempts.getFirst().get("exam_id");
        UUID studentId = (UUID) attempts.getFirst().get("candidate_id");
        SecuritySessionView session = startOrGet(organisationId, examId, studentId);
        if (session.attemptId() == null) {
            jdbc.update("""
                    UPDATE exam_security_sessions SET attempt_id = ?, version = version + 1 WHERE id = ?
                    """, attemptId, session.id());
            return getById(session.id());
        }
        return session;
    }

    private int countSavedAnswers(UUID attemptId) {
        try {
            Integer count = jdbc.queryForObject("""
                    SELECT CASE WHEN answers_json IS NULL OR jsonb_typeof(answers_json) <> 'object'
                        THEN 0 ELSE (SELECT COUNT(*) FROM jsonb_object_keys(answers_json))::int END
                    FROM exam_attempts WHERE id = ?
                    """, Integer.class, attemptId);
            return count == null ? 0 : count;
        } catch (Exception ignored) {
            return 0;
        }
    }

    private UUID lookupExamUniversityId(UUID organisationId, UUID examId) {
        List<UUID> rows = jdbc.queryForList(
                "SELECT university_id FROM examinations WHERE id = ? AND organisation_id = ?",
                UUID.class, examId, organisationId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("Examination");
        }
        return rows.getFirst();
    }

    private SecuritySessionView getById(UUID id) {
        return jdbc.queryForObject("SELECT * FROM exam_security_sessions WHERE id = ?", this::mapSession, id);
    }

    private void writeAudit(
            UUID organisationId, UUID universityId, UUID examId, UUID attemptId, UUID securitySessionId,
            UUID studentId, UUID actorId, String actorRole, String eventType, String severity, String details) {
        jdbc.update("""
                INSERT INTO exam_security_audit_logs (
                    organisation_id, university_id, exam_id, attempt_id, security_session_id,
                    student_id, actor_id, actor_role, event_type, severity, details
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, organisationId, universityId, examId, attemptId, securitySessionId,
                studentId, actorId, actorRole, eventType, severity, details);
    }

    private SecuritySessionView mapSession(ResultSet rs, int i) throws SQLException {
        return new SecuritySessionView(
                rs.getObject("id", UUID.class),
                rs.getObject("exam_id", UUID.class),
                rs.getObject("attempt_id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getObject("university_id", UUID.class),
                SecuritySessionStatus.valueOf(rs.getString("status")),
                rs.getBoolean("auth_verified"),
                rs.getBoolean("eligibility_verified"),
                rs.getBoolean("schedule_verified"),
                rs.getBoolean("admit_card_verified"),
                rs.getBoolean("webcam_verified"),
                rs.getBoolean("microphone_verified"),
                rs.getBoolean("room_inspection_verified"),
                rs.getBoolean("screen_share_verified"),
                rs.getBoolean("monitoring_ready"),
                rs.getBoolean("screen_share_active"),
                rs.getInt("warning_count"),
                rs.getInt("violation_count"),
                rs.getString("locked_reason"),
                JdbcValueUtils.toInstant(rs.getTimestamp("locked_at")),
                JdbcValueUtils.toInstant(rs.getTimestamp("verified_at")),
                JdbcValueUtils.toInstant(rs.getTimestamp("started_at")),
                JdbcValueUtils.toInstant(rs.getTimestamp("ended_at")),
                rs.getLong("version")
        );
    }

    private ScreenShareSessionView mapScreenShare(ResultSet rs, int i) throws SQLException {
        return new ScreenShareSessionView(
                rs.getObject("id", UUID.class),
                rs.getObject("security_session_id", UUID.class),
                rs.getObject("exam_id", UUID.class),
                rs.getObject("attempt_id", UUID.class),
                rs.getString("display_surface"),
                rs.getString("status"),
                JdbcValueUtils.toInstant(rs.getTimestamp("started_at")),
                JdbcValueUtils.toInstant(rs.getTimestamp("ended_at")),
                rs.getString("ended_reason")
        );
    }

    private TerminationRecordView mapTermination(ResultSet rs, int i) throws SQLException {
        return new TerminationRecordView(
                rs.getObject("id", UUID.class),
                rs.getObject("exam_id", UUID.class),
                rs.getObject("attempt_id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getString("trigger_type"),
                rs.getString("reason"),
                rs.getInt("answers_preserved_count"),
                rs.getObject("terminated_by", UUID.class),
                JdbcValueUtils.toInstant(rs.getTimestamp("terminated_at")),
                rs.getString("appeal_status")
        );
    }
}
