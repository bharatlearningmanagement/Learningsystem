package com.lms.exam.service.proctoring.configuration;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.proctoring.common.PreExamStatus;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ExamEntryValidationServiceImpl implements ExamEntryValidationService {
    private final JdbcTemplate jdbc;
    private final ProctoringPolicyService policyService;

    public ExamEntryValidationServiceImpl(JdbcTemplate jdbc, ProctoringPolicyService policyService) {
        this.jdbc = jdbc;
        this.policyService = policyService;
    }

    @Override
    public DeviceCheckResult recordDeviceCheck(
            UUID organisationId,
            UUID examId,
            UUID candidateId,
            DeviceCheckSubmission s) {
        ProctoringPolicyService.ProctoringPolicy policy = policyService.getPolicy(organisationId, examId);
        boolean ok = s.networkConnected()
                && s.monitoringConnected()
                && (!policy.webcamRequired() || s.webcamAvailable())
                && (!policy.microphoneRequired() || s.microphoneAvailable())
                && (!policy.recordingRequired() || s.recordingCapable())
                && (!policy.instructionsAckRequired() || s.instructionsAcknowledged())
                && (!policy.monitoringNoticeRequired() || (s.monitoringNoticeAcknowledged() && s.permissionsGranted()));

        PreExamStatus status = ok ? PreExamStatus.VERIFIED : PreExamStatus.FAILED;
        Instant now = Instant.now();
        Instant expiresAt = now.plus(policy.deviceCheckValidityMinutes(), ChronoUnit.MINUTES);
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO pre_exam_device_checks (
                    id, organisation_id, exam_id, candidate_id,
                    webcam_available, microphone_available, network_connected,
                    monitoring_connected, recording_capable, instructions_acknowledged,
                    monitoring_notice_acknowledged, permissions_granted, status, checked_at, expires_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id, organisationId, examId, candidateId,
                s.webcamAvailable(), s.microphoneAvailable(), s.networkConnected(),
                s.monitoringConnected(), s.recordingCapable(), s.instructionsAcknowledged(),
                s.monitoringNoticeAcknowledged(), s.permissionsGranted(), status.name(),
                java.sql.Timestamp.from(now), java.sql.Timestamp.from(expiresAt));
        return jdbc.queryForObject("SELECT * FROM pre_exam_device_checks WHERE id = ?", this::mapCheck, id);
    }

    @Override
    @Transactional(readOnly = true)
    public EntryValidationResult validateEntry(UUID organisationId, UUID examId, UUID candidateId) {
        ProctoringPolicyService.ProctoringPolicy policy = policyService.getPolicy(organisationId, examId);
        AcademicEligibilityResult academic = evaluateAcademicEligibility(organisationId, examId, candidateId);
        PreExamReadinessResult readiness = evaluatePreExamReadiness(organisationId, examId, candidateId, policy);
        boolean allowed = academic.eligible() && readiness.ready();
        return new EntryValidationResult(allowed, academic, readiness, Instant.now());
    }

    private AcademicEligibilityResult evaluateAcademicEligibility(UUID organisationId, UUID examId, UUID candidateId) {
        List<String> failures = new ArrayList<>();

        Boolean published = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM examinations WHERE id = ? AND organisation_id = ? AND status = 'PUBLISHED'
                )
                """, Boolean.class, examId, organisationId);
        boolean examPublished = Boolean.TRUE.equals(published);
        if (!examPublished) failures.add("Examination is not published");

        var assignmentRows = jdbc.query("""
                SELECT id, max_attempts FROM exam_assignments
                WHERE exam_id = ? AND candidate_id = ? AND assignment_status = 'ASSIGNED'
                """, (rs, row) -> new AssignmentRow(rs.getObject("id", UUID.class), rs.getInt("max_attempts")),
                examId, candidateId);
        boolean assigned = !assignmentRows.isEmpty();
        if (!assigned) failures.add("Candidate is not assigned to this examination");

        Boolean scheduleOk = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM exam_schedules
                    WHERE exam_id = ? AND status = 'SCHEDULED'
                      AND start_time <= CURRENT_TIMESTAMP AND end_time > CURRENT_TIMESTAMP
                )
                """, Boolean.class, examId);
        boolean scheduleActive = Boolean.TRUE.equals(scheduleOk);
        if (!scheduleActive) failures.add("Examination is not currently within its active schedule");

        boolean attemptsRemaining = false;
        if (assigned) {
            AssignmentRow a = assignmentRows.getFirst();
            Integer examMaxAttempts = jdbc.queryForObject(
                    "SELECT max_attempts FROM exam_settings WHERE exam_id = ?", Integer.class, examId);
            int limit = Math.min(a.maxAttempts(), examMaxAttempts == null ? a.maxAttempts() : examMaxAttempts);
            Integer used = jdbc.queryForObject(
                    "SELECT count(*) FROM exam_attempts WHERE assignment_id = ?", Integer.class, a.id());
            Integer active = jdbc.queryForObject(
                    "SELECT count(*) FROM exam_attempts WHERE assignment_id = ? AND status = 'IN_PROGRESS'",
                    Integer.class, a.id());
            attemptsRemaining = (used != null && used < limit) || (active != null && active > 0);
            if (!attemptsRemaining) failures.add("Maximum number of examination attempts reached");
        }

        boolean eligible = examPublished && assigned && scheduleActive && attemptsRemaining;
        return new AcademicEligibilityResult(eligible, examPublished, assigned, scheduleActive,
                attemptsRemaining, failures);
    }

    private PreExamReadinessResult evaluatePreExamReadiness(
            UUID organisationId, UUID examId, UUID candidateId, ProctoringPolicyService.ProctoringPolicy policy) {
        if (!policy.hasAnyPreExamRequirement()) {
            return new PreExamReadinessResult(PreExamStatus.VERIFIED, true, true, true, true, true, true, true,
                    List.of());
        }
        List<String> pending = new ArrayList<>();
        boolean pendingReview = false;

        boolean admitOk = true;
        if (policy.admitCardRequired()) {
            List<String> statuses = jdbc.query(
                    "SELECT status FROM exam_admit_cards WHERE exam_id = ? AND candidate_id = ?",
                    (rs, row) -> rs.getString("status"), examId, candidateId);
            String st = statuses.isEmpty() ? null : statuses.getFirst();
            admitOk = "APPROVED".equals(st);
            if (!admitOk) {
                if ("PENDING_REVIEW".equals(st)) {
                    pendingReview = true;
                    pending.add("Admit card is pending review");
                } else {
                    pending.add("Approved admit card is required");
                }
            }
        }

        boolean roomOk = true;
        if (policy.roomInspectionRequired()) {
            List<String> statuses = jdbc.query(
                    "SELECT status FROM room_inspections WHERE exam_id = ? AND candidate_id = ?",
                    (rs, row) -> rs.getString("status"), examId, candidateId);
            String st = statuses.isEmpty() ? null : statuses.getFirst();
            roomOk = "APPROVED".equals(st);
            if (!roomOk) {
                if ("PENDING_REVIEW".equals(st)) {
                    pendingReview = true;
                    pending.add("Room inspection is pending review");
                } else {
                    pending.add("Approved room inspection is required");
                }
            }
        }

        List<DeviceCheckResult> latestChecks = jdbc.query("""
                SELECT * FROM pre_exam_device_checks
                WHERE organisation_id = ? AND exam_id = ? AND candidate_id = ?
                ORDER BY checked_at DESC LIMIT 1
                """, this::mapCheck, organisationId, examId, candidateId);
        DeviceCheckResult latest = latestChecks.isEmpty() ? null : latestChecks.getFirst();
        boolean checkFresh = latest != null && latest.expiresAt().isAfter(Instant.now());
        boolean deviceOk = checkFresh && latest.status() == PreExamStatus.VERIFIED;
        boolean instructionsOk = !policy.instructionsAckRequired() || (checkFresh && latest.instructionsAcknowledged());
        boolean noticeOk = !policy.monitoringNoticeRequired()
                || (checkFresh && latest.monitoringNoticeAcknowledged() && latest.permissionsGranted());
        boolean identityOk = !policy.identityVerificationRequired()
                || (checkFresh && (latest.identityVerified() || latest.alternativeVerificationApproved()));

        if (!deviceOk && (policy.webcamRequired() || policy.microphoneRequired() || policy.recordingRequired())) {
            pending.add(latest == null
                    ? "Pre-exam device check has not been completed"
                    : checkFresh ? "Pre-exam device check failed" : "Pre-exam device check has expired");
        }
        if (!instructionsOk) pending.add("Examination instructions acknowledgement is required");
        if (!noticeOk) pending.add("Monitoring notice acknowledgement and permissions are required");
        if (!identityOk) pending.add("Identity verification is required");

        boolean ready = admitOk && roomOk && deviceOk && instructionsOk && noticeOk && identityOk;
        PreExamStatus overall;
        if (ready) {
            overall = PreExamStatus.VERIFIED;
        } else if (pendingReview) {
            overall = PreExamStatus.PENDING_REVIEW;
        } else if (latest != null && !checkFresh) {
            overall = PreExamStatus.EXPIRED;
        } else if (latest == null && admitOk && roomOk) {
            overall = PreExamStatus.NOT_STARTED;
        } else {
            overall = PreExamStatus.FAILED;
        }
        return new PreExamReadinessResult(overall, ready, admitOk, roomOk, deviceOk, instructionsOk,
                noticeOk, identityOk, pending);
    }

    private DeviceCheckResult mapCheck(ResultSet rs, int row) throws SQLException {
        return new DeviceCheckResult(
                rs.getObject("id", UUID.class),
                rs.getObject("exam_id", UUID.class),
                rs.getObject("candidate_id", UUID.class),
                PreExamStatus.valueOf(rs.getString("status")),
                rs.getBoolean("webcam_available"),
                rs.getBoolean("microphone_available"),
                rs.getBoolean("network_connected"),
                rs.getBoolean("monitoring_connected"),
                rs.getBoolean("recording_capable"),
                rs.getBoolean("instructions_acknowledged"),
                rs.getBoolean("monitoring_notice_acknowledged"),
                rs.getBoolean("permissions_granted"),
                rs.getBoolean("identity_verified"),
                rs.getBoolean("alternative_verification_approved"),
                rs.getTimestamp("checked_at").toInstant(),
                rs.getTimestamp("expires_at").toInstant());
    }

    private record AssignmentRow(UUID id, int maxAttempts) {}
}
