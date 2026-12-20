package com.lms.exam.api.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.time.Instant;

public record ScheduleRequest(
        @NotNull Instant startTime,
        @NotNull Instant endTime,
        @NotBlank String timeZone,
        boolean lateEntryAllowed) {
}
