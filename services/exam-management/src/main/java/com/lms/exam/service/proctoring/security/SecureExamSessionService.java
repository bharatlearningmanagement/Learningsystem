package com.lms.exam.service.proctoring.security;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface SecureExamSessionService {
    enum SecuritySessionStatus {
        NOT_STARTED, SECURITY_VERIFICATION, READY, IN_PROGRESS,
        LOCKED, UNDER_REVIEW, SUBMITTED, TERMINATED, COMPLETED
    }

    enum ScreenShareEvent {
        STOPPED, INTERRUPTED, SOURCE_CHANGED, CLOSED
    }

    enum TerminationTrigger {
        CRITICAL_VIOLATION, VIOLATION_LIMIT_EXCEEDED, PROCTOR_TERMINATION,
        TIME_EXPIRED, ADMIN_TERMINATION
    }

    record SecuritySessionView(
            UUID id,
            UUID examId,
            UUID attemptId,
            UUID studentId,
            UUID universityId,
            SecuritySessionStatus status,
            boolean authVerified,
            boolean eligibilityVerified,
            boolean scheduleVerified,
            boolean admitCardVerified,
            boolean webcamVerified,
            boolean microphoneVerified,
            boolean roomInspectionVerified,
            boolean screenShareVerified,
            boolean monitoringReady,
            boolean screenShareActive,
            int warningCount,
            int violationCount,
            String lockedReason,
            Instant lockedAt,
            Instant verifiedAt,
            Instant startedAt,
            Instant endedAt,
            long version
    ) {
    }

    record ScreenShareSessionView(
            UUID id,
            UUID securitySessionId,
            UUID examId,
            UUID attemptId,
            String displaySurface,
            String status,
            Instant startedAt,
            Instant endedAt,
            String endedReason
    ) {
    }

    record TerminationRecordView(
            UUID id,
            UUID examId,
            UUID attemptId,
            UUID studentId,
            String triggerType,
            String reason,
            int answersPreservedCount,
            UUID terminatedBy,
            Instant terminatedAt,
            String appealStatus
    ) {
    }

    record SecurityAuditEntry(
            UUID id,
            UUID examId,
            UUID attemptId,
            UUID studentId,
            UUID actorId,
            String actorRole,
            String eventType,
            String severity,
            String details,
            Instant occurredAt
    ) {
    }

    SecuritySessionView startOrGet(UUID organisationId, UUID examId, UUID studentId);

    SecuritySessionView getStatus(UUID organisationId, UUID examId, UUID studentId);

    SecuritySessionView verifyReadiness(UUID organisationId, UUID examId, UUID studentId);

    ScreenShareSessionView startScreenShare(UUID organisationId, UUID examId, UUID studentId, String displaySurface);

    SecuritySessionView recordScreenShareEvent(
            UUID organisationId, UUID examId, UUID studentId, UUID screenShareSessionId,
            ScreenShareEvent event, String reason);

    SecuritySessionView warnStudent(UUID organisationId, UUID attemptId, UUID actorId, String actorRole, String message);

    SecuritySessionView lockAttempt(UUID organisationId, UUID attemptId, UUID actorId, String actorRole, String reason);

    SecuritySessionView unlockAttempt(UUID organisationId, UUID attemptId, UUID actorId, String actorRole, String notes);

    TerminationRecordView terminateAttempt(
            UUID organisationId, UUID attemptId, UUID actorId, String actorRole,
            TerminationTrigger trigger, String reason);

    List<SecurityAuditEntry> auditHistory(UUID organisationId, UUID examId, int limit);
}
