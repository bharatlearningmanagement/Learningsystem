package com.lms.exam.bean.response;

import java.time.Instant;
import java.util.UUID;

public record AssignmentResponse(
        UUID id,
        UUID examId,
        UUID candidateId,
        String status,
        int maxAttempts,
        UUID assignedBy,
        Instant assignedAt) {
}
