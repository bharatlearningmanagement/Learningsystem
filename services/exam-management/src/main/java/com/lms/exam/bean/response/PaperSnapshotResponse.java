package com.lms.exam.bean.response;

import java.time.Instant;
import java.util.UUID;

public record PaperSnapshotResponse(
        UUID id,
        UUID examId,
        int version,
        String contentHash,
        String selectionCriteria,
        String status,
        UUID createdBy,
        Instant createdAt,
        Instant publishedAt) {
}
