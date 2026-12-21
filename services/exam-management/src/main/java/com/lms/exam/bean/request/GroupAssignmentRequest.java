package com.lms.exam.bean.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

import java.util.UUID;

public record GroupAssignmentRequest(@NotNull UUID groupId, @Positive int maxAttempts) {
}
