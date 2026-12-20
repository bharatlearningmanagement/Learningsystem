package com.lms.exam.api.response;

import com.lms.exam.domain.PaperSnapshotStatus;

import java.time.Instant;
import java.util.UUID;

public record PaperSnapshotResponse(
        UUID id,
        UUID examId,
        int version,
        String contentHash,
        PaperSnapshotStatus status,
        UUID createdBy,
        Instant createdAt,
        Instant publishedAt) {
}
