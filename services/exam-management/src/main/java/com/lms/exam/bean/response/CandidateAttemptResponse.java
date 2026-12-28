package com.lms.exam.bean.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import java.util.Set;

public record CandidateAttemptResponse(
        UUID attemptId,
        UUID examId,
        String examName,
        int attemptNumber,
        String status,
        String gradingStatus,
        Map<String, String> answers,
        UUID currentQuestionVersionId,
        Set<UUID> markedForReview,
        BigDecimal score,
        BigDecimal maximumScore,
        String outcome,
        Instant startedAt,
        Instant deadlineAt,
        Instant submittedAt) {
}
