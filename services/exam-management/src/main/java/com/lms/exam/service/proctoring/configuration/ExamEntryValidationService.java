package com.lms.exam.service.proctoring.configuration;

import com.lms.exam.service.proctoring.common.PreExamStatus;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Evaluates exam entry by separating:
 *   A. Academic eligibility (permanent/authoritative status)
 *   B. Pre-examination readiness (transient device/verification status)
 */
public interface ExamEntryValidationService {

    DeviceCheckResult recordDeviceCheck(
            UUID organisationId,
            UUID examId,
            UUID candidateId,
            DeviceCheckSubmission submission);

    EntryValidationResult validateEntry(UUID organisationId, UUID examId, UUID candidateId);

    record DeviceCheckSubmission(
            boolean webcamAvailable,
            boolean microphoneAvailable,
            boolean networkConnected,
            boolean monitoringConnected,
            boolean recordingCapable,
            boolean instructionsAcknowledged,
            boolean monitoringNoticeAcknowledged,
            boolean permissionsGranted) {}

    record DeviceCheckResult(
            UUID id,
            UUID examId,
            UUID candidateId,
            PreExamStatus status,
            boolean webcamAvailable,
            boolean microphoneAvailable,
            boolean networkConnected,
            boolean monitoringConnected,
            boolean recordingCapable,
            boolean instructionsAcknowledged,
            boolean monitoringNoticeAcknowledged,
            boolean permissionsGranted,
            boolean identityVerified,
            boolean alternativeVerificationApproved,
            Instant checkedAt,
            Instant expiresAt) {}

    record AcademicEligibilityResult(
            boolean eligible,
            boolean examPublished,
            boolean assigned,
            boolean scheduleActive,
            boolean attemptsRemaining,
            List<String> failureReasons) {}

    record PreExamReadinessResult(
            PreExamStatus status,
            boolean ready,
            boolean admitCardSatisfied,
            boolean roomInspectionSatisfied,
            boolean deviceCheckSatisfied,
            boolean instructionsAcknowledged,
            boolean monitoringNoticeAcknowledged,
            boolean identityVerified,
            List<String> pendingOrFailedChecks) {}

    record EntryValidationResult(
            boolean allowedToStart,
            AcademicEligibilityResult academicEligibility,
            PreExamReadinessResult preExamReadiness,
            Instant evaluatedAt) {}
}
