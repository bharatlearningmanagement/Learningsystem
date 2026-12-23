package com.lms.exam.service.proctoring.configuration;

import java.time.Instant;
import java.util.UUID;

/**
 * Per-examination configurable proctoring and pre-exam verification requirements.
 */
public interface ProctoringPolicyService {

    ProctoringPolicy getPolicy(UUID organisationId, UUID examId);

    ProctoringPolicy upsertPolicy(UUID organisationId, UUID examId, UUID actorId, ProctoringPolicyRequest request);

    record ProctoringPolicy(
            UUID examId,
            UUID organisationId,
            boolean admitCardRequired,
            boolean roomInspectionRequired,
            boolean identityVerificationRequired,
            boolean webcamRequired,
            boolean microphoneRequired,
            boolean screenShareRequired,
            boolean recordingRequired,
            boolean audioRecordingEnabled,
            boolean instructionsAckRequired,
            boolean monitoringNoticeRequired,
            int deviceCheckValidityMinutes,
            int alertCooldownSeconds,
            int retentionDays,
            UUID updatedBy,
            Instant updatedAt,
            long version) {

        public static ProctoringPolicy defaultFor(UUID organisationId, UUID examId) {
            return new ProctoringPolicy(
                    examId, organisationId,
                    false, false, false, false, false, false, false, false, false, false,
                    30, 60, 90, null, null, 0L);
        }

        public boolean hasAnyPreExamRequirement() {
            return admitCardRequired
                    || roomInspectionRequired
                    || identityVerificationRequired
                    || webcamRequired
                    || microphoneRequired
                    || screenShareRequired
                    || recordingRequired
                    || instructionsAckRequired
                    || monitoringNoticeRequired;
        }
    }

    record ProctoringPolicyRequest(
            boolean admitCardRequired,
            boolean roomInspectionRequired,
            boolean identityVerificationRequired,
            boolean webcamRequired,
            boolean microphoneRequired,
            boolean screenShareRequired,
            boolean recordingRequired,
            boolean audioRecordingEnabled,
            boolean instructionsAckRequired,
            boolean monitoringNoticeRequired,
            int deviceCheckValidityMinutes,
            int alertCooldownSeconds,
            int retentionDays) {}
}
