package com.lms.exam.bean.request;

import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.JsonNode;

import java.time.Instant;

public record ProctorEventRequest(
        @NotNull String eventType,
        @NotNull Instant occurredAt,
        @NotNull JsonNode metadata) {
}
