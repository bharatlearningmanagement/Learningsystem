package com.lms.exam.query.metadata;

import com.lms.exam.query.model.DateRangePreset;
import com.lms.exam.query.model.ExportFormat;
import com.lms.exam.query.model.SortDirection;

import java.util.List;
import java.util.Set;

public record ResolvedFilterMetadataResponse(
        String resourceKey,
        String title,
        String defaultSortField,
        SortDirection defaultSortDirection,
        boolean allowOrCombinator,
        boolean canExportAllAuthorised,
        Set<ExportFormat> allowedExportFormats,
        List<DateRangePreset> availableDatePresets,
        int defaultPageSize,
        int maxPageSize,
        int maxActiveFilters,
        long searchDebounceMs,
        int maxExportRows,
        String defaultTimezone,
        List<FieldMetadata> fields,
        List<String> defaultExportColumns
) {
}
