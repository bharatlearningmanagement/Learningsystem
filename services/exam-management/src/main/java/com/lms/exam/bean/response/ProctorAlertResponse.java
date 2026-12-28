package com.lms.exam.bean.response;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record ProctorAlertResponse(
        UUID eventId, UUID attemptId, UUID candidateId, String eventType,
        Instant occurredAt, Instant receivedAt, Map<String, String> metadata,
        Instant acknowledgedAt, UUID acknowledgedBy) {
}
