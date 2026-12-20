package com.lms.exam.api.response;

import com.lms.exam.domain.AttemptStatus;
import com.lms.exam.domain.GradingStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record CandidateAttemptResponse(
        UUID attemptId,
        UUID examId,
        int attemptNumber,
        AttemptStatus status,
        GradingStatus gradingStatus,
        Map<String, String> answers,
        BigDecimal score,
        BigDecimal maximumScore,
        Instant startedAt,
        Instant deadlineAt,
        Instant submittedAt) {
}
