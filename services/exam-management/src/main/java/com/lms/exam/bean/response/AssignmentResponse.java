package com.lms.exam.bean.response;

import com.lms.exam.domain.AssignmentStatus;

import java.time.Instant;
import java.util.UUID;

public record AssignmentResponse(
        UUID id,
        UUID examId,
        UUID candidateId,
        AssignmentStatus status,
        int maxAttempts,
        UUID assignedBy,
        Instant assignedAt) {
}
