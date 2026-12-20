package com.lms.exam.api.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.UUID;

public record AssignmentRequest(@NotNull UUID candidateId, @Positive int maxAttempts) {
}
