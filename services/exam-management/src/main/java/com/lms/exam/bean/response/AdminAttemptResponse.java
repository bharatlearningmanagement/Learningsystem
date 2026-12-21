package com.lms.exam.bean.response;

import com.lms.exam.domain.GradingStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AdminAttemptResponse(
        UUID attemptId, UUID candidateId, UUID paperSnapshotId, int attemptNumber,
        GradingStatus gradingStatus, BigDecimal score, BigDecimal maximumScore,
        String outcome, Instant submittedAt) {
}
