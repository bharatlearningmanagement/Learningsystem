package com.lms.exam.bean.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ExamResponse(
        UUID id,
        UUID universityId,
        String code,
        String name,
        String description,
        UUID categoryId,
        String type,
        String mode,
        int durationMinutes,
        BigDecimal passingMarks,
        BigDecimal passingPercentage,
        String instructions,
        String status,
        UUID createdBy,
        UUID submittedBy,
        Instant submittedAt,
        UUID reviewedBy,
        Instant reviewedAt,
        UUID approvedBy,
        String approvalComment,
        String returnReason,
        UUID publishedBy,
        Instant publishedAt,
        Instant createdAt,
        Instant updatedAt,
        long version,
        Instant resultsPublishedAt) {
}
