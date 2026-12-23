package com.lms.exam.service.proctoring.configuration;

import com.lms.exam.application.ApiException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class ProctoringPolicyServiceImpl implements ProctoringPolicyService {
    private final JdbcTemplate jdbc;

    public ProctoringPolicyServiceImpl(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    @Transactional(readOnly = true)
    public ProctoringPolicy getPolicy(UUID organisationId, UUID examId) {
        requireExam(organisationId, examId);
        List<ProctoringPolicy> rows = jdbc.query(
                "SELECT * FROM exam_proctoring_policies WHERE exam_id = ? AND organisation_id = ?",
                this::map, examId, organisationId);
        return rows.isEmpty() ? ProctoringPolicy.defaultFor(organisationId, examId) : rows.getFirst();
    }

    @Override
    public ProctoringPolicy upsertPolicy(UUID organisationId, UUID examId, UUID actorId, ProctoringPolicyRequest r) {
        requireExam(organisationId, examId);
        if (r.deviceCheckValidityMinutes() < 1 || r.deviceCheckValidityMinutes() > 1440) {
            throw ApiException.badRequest("deviceCheckValidityMinutes must be between 1 and 1440");
        }
        if (r.alertCooldownSeconds() < 0 || r.alertCooldownSeconds() > 3600) {
            throw ApiException.badRequest("alertCooldownSeconds must be between 0 and 3600");
        }
        if (r.retentionDays() < 1 || r.retentionDays() > 3650) {
            throw ApiException.badRequest("retentionDays must be between 1 and 3650");
        }
        int updated = jdbc.update("""
                UPDATE exam_proctoring_policies
                SET admit_card_required = ?, room_inspection_required = ?,
                    identity_verification_required = ?, webcam_required = ?,
                    microphone_required = ?, screen_share_required = ?,
                    recording_required = ?, audio_recording_enabled = ?,
                    instructions_ack_required = ?, monitoring_notice_required = ?,
                    device_check_validity_minutes = ?, alert_cooldown_seconds = ?,
                    retention_days = ?, updated_by = ?, updated_at = clock_timestamp(),
                    version = version + 1
                WHERE exam_id = ? AND organisation_id = ?
                """,
                r.admitCardRequired(), r.roomInspectionRequired(),
                r.identityVerificationRequired(), r.webcamRequired(),
                r.microphoneRequired(), r.screenShareRequired(),
                r.recordingRequired(), r.audioRecordingEnabled(),
                r.instructionsAckRequired(), r.monitoringNoticeRequired(),
                r.deviceCheckValidityMinutes(), r.alertCooldownSeconds(),
                r.retentionDays(), actorId, examId, organisationId);
        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO exam_proctoring_policies (
                        exam_id, organisation_id, admit_card_required, room_inspection_required,
                        identity_verification_required, webcam_required, microphone_required,
                        screen_share_required, recording_required, audio_recording_enabled,
                        instructions_ack_required, monitoring_notice_required,
                        device_check_validity_minutes, alert_cooldown_seconds, retention_days, updated_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    examId, organisationId, r.admitCardRequired(), r.roomInspectionRequired(),
                    r.identityVerificationRequired(), r.webcamRequired(), r.microphoneRequired(),
                    r.screenShareRequired(), r.recordingRequired(), r.audioRecordingEnabled(),
                    r.instructionsAckRequired(), r.monitoringNoticeRequired(),
                    r.deviceCheckValidityMinutes(), r.alertCooldownSeconds(), r.retentionDays(), actorId);
        }
        return getPolicy(organisationId, examId);
    }

    private void requireExam(UUID organisationId, UUID examId) {
        Boolean exists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM examinations WHERE id = ? AND organisation_id = ?)",
                Boolean.class, examId, organisationId);
        if (!Boolean.TRUE.equals(exists)) throw ApiException.notFound("Examination");
    }

    private ProctoringPolicy map(ResultSet rs, int row) throws SQLException {
        return new ProctoringPolicy(
                rs.getObject("exam_id", UUID.class),
                rs.getObject("organisation_id", UUID.class),
                rs.getBoolean("admit_card_required"),
                rs.getBoolean("room_inspection_required"),
                rs.getBoolean("identity_verification_required"),
                rs.getBoolean("webcam_required"),
                rs.getBoolean("microphone_required"),
                rs.getBoolean("screen_share_required"),
                rs.getBoolean("recording_required"),
                rs.getBoolean("audio_recording_enabled"),
                rs.getBoolean("instructions_ack_required"),
                rs.getBoolean("monitoring_notice_required"),
                rs.getInt("device_check_validity_minutes"),
                rs.getInt("alert_cooldown_seconds"),
                rs.getInt("retention_days"),
                rs.getObject("updated_by", UUID.class),
                rs.getTimestamp("updated_at") == null ? null : rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"));
    }
}
