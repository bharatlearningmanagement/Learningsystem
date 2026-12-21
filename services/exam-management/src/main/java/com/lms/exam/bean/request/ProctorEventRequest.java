package com.lms.exam.bean.request;

import com.lms.exam.domain.ProctorEventType;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.JsonNode;

import java.time.Instant;

public record ProctorEventRequest(
        @NotNull ProctorEventType eventType,
        @NotNull Instant occurredAt,
        @NotNull JsonNode metadata) {
}
