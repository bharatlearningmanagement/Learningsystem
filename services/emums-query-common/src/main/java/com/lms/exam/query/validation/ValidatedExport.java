package com.lms.exam.query.validation;

import com.lms.exam.query.metadata.FieldMetadata;
import com.lms.exam.query.model.ExportFormat;
import com.lms.exam.query.model.ExportScope;

import java.util.List;

public record ValidatedExport(
        ExportFormat format,
        ExportScope scope,
        ValidatedQuery query,
        List<FieldMetadata> exportColumns,
        List<String> selectedIds,
        boolean async
) {
}
