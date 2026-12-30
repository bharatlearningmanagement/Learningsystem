package com.lms.exam.query.model;

import java.time.Instant;
import java.util.UUID;

public record ExportJobView(
        UUID jobId,
        String resourceKey,
        ExportFormat format,
        ExportScope scope,
        String status,
        long totalRecords,
        String fileName,
        String contentType,
        Long sizeBytes,
        String queryDigest,
        String requestedBy,
        Instant createdAt,
        Instant completedAt,
        Instant expiresAt,
        String downloadUrl,
        String errorMessage
) {
}
