package com.lms.exam.bean.response;

import com.lms.exam.domain.ExamMode;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.domain.ExamType;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record ExamResponse(
        UUID id,
        String code,
        String name,
        String description,
        UUID categoryId,
        ExamType type,
        ExamMode mode,
        int durationMinutes,
        BigDecimal passingMarks,
        BigDecimal passingPercentage,
        String instructions,
        ExamStatus status,
        UUID createdBy,
        Instant createdAt,
        Instant updatedAt,
        long version,
        Instant resultsPublishedAt) {
}
