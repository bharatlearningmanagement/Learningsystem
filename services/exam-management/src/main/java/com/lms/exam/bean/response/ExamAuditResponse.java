package com.lms.exam.bean.response;

import java.time.Instant;
import java.util.UUID;

public record ExamAuditResponse(
        UUID id,
        UUID examId,
        String action,
        UUID performedBy,
        Object oldValues,
        Object newValues,
        UUID correlationId,
        Instant createdAt) {
}
