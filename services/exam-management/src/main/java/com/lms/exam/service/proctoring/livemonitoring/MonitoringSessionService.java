package com.lms.exam.service.proctoring.livemonitoring;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Manages the full lifecycle of monitoring sessions (initialise, activate, reconnect,
 * stop, expire) and records append-only monitoring events.
 */
public interface MonitoringSessionService {

    MonitoringHeartbeatService.Session initializeForAttempt(UUID organisationId, UUID attemptId, UUID actorId);

    void stopForAttempt(UUID attemptId, String reason);

    void recordEvent(
            UUID organisationId,
            UUID sessionId,
            UUID attemptId,
            String eventType,
            String severity,
            String description,
            Map<String, Object> metadata);

    List<MonitoringEvent> eventsForSession(UUID organisationId, UUID examId, UUID sessionId, int page, int size);

    record MonitoringEvent(
            UUID id,
            UUID sessionId,
            UUID attemptId,
            String eventType,
            String severity,
            String description,
            String metadataJson,
            Instant occurredAt) {}
}
