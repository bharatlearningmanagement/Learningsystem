package com.lms.exam.bean.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

public record AdminAttemptResponse(
        UUID attemptId, UUID candidateId, UUID paperSnapshotId, int attemptNumber,
        String gradingStatus, BigDecimal score, BigDecimal maximumScore,
        String outcome, Instant submittedAt) {
}
