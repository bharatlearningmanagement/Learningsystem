package com.lms.exam.query.model;

import java.util.List;

public record ExportRequest(
        ExportFormat format,
        ExportScope scope,
        UnifiedQueryRequest query,
        List<String> columns,
        List<String> selectedIds,
        Boolean async
) {
}
