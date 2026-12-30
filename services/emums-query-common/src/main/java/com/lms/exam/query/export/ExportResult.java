package com.lms.exam.query.export;

import com.lms.exam.query.model.ExportFormat;
import com.lms.exam.query.model.ExportScope;

import java.time.Instant;

public record ExportResult(
        ExportFormat format,
        ExportScope scope,
        String fileName,
        String contentType,
        long recordCount,
        String queryDigest,
        Instant evaluatedAt,
        byte[] content
) {
}
