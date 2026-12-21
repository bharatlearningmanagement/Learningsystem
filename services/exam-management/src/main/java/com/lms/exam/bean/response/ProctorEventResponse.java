package com.lms.exam.bean.response;

import com.lms.exam.domain.ProctorEventType;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record ProctorEventResponse(
        UUID eventId, UUID attemptId, UUID candidateId, ProctorEventType eventType,
        Instant occurredAt, Instant receivedAt, Map<String, String> metadata) {
}
