package com.lms.exam.bean.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.UUID;

public record BulkAssignmentRequest(
        @NotEmpty @Size(max = 500) List<@NotNull UUID> candidateIds,
        @Positive int maxAttempts) {
}
