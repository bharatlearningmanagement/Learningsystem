package com.lms.exam.bean.response;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.UUID;

public record ExamAuditResponse(
        UUID id,
        UUID examId,
        String action,
        UUID performedBy,
        JsonNode oldValues,
        JsonNode newValues,
        UUID correlationId,
        Instant createdAt) {
}
