package com.lms.exam.bean.response;

import com.lms.exam.domain.PaperSnapshotStatus;

import java.time.Instant;
import java.util.UUID;

public record PaperSnapshotResponse(
        UUID id,
        UUID examId,
        int version,
        String contentHash,
        String selectionCriteria,
        PaperSnapshotStatus status,
        UUID createdBy,
        Instant createdAt,
        Instant publishedAt) {
}
