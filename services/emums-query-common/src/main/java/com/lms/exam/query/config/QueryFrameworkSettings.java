package com.lms.exam.query.config;

import com.lms.exam.query.model.DateRangePreset;
import com.lms.exam.query.model.ExportFormat;

import java.util.List;
import java.util.Set;

/**
 * Operational settings governing unified query limits, timeouts, presets, and exports.
 * Each microservice binds these from externalized configuration rather than hardcoding limits.
 */
public record QueryFrameworkSettings(
        int defaultPageSize,
        int maxPageSize,
        int maxActiveFilters,
        int maxSearchLength,
        String defaultTimezone,
        long searchDebounceMs,
        int maxExportRows,
        int asyncExportThresholdRows,
        int exportRetentionHours,
        int exportJobTimeoutSeconds,
        int savedFilterMaxPerPage,
        Set<ExportFormat> allowedExportFormats,
        List<DateRangePreset> availableDatePresets
) {
    public QueryFrameworkSettings {
        if (defaultPageSize <= 0) defaultPageSize = 20;
        if (maxPageSize < defaultPageSize) maxPageSize = Math.max(defaultPageSize, 100);
        if (maxActiveFilters <= 0) maxActiveFilters = 20;
        if (maxSearchLength <= 0) maxSearchLength = 200;
        if (defaultTimezone == null || defaultTimezone.isBlank()) defaultTimezone = "Asia/Kolkata";
        if (searchDebounceMs <= 0) searchDebounceMs = 300;
        if (maxExportRows <= 0) maxExportRows = 50_000;
        if (asyncExportThresholdRows <= 0) asyncExportThresholdRows = 500;
        if (exportRetentionHours <= 0) exportRetentionHours = 24;
        if (exportJobTimeoutSeconds <= 0) exportJobTimeoutSeconds = 300;
        if (savedFilterMaxPerPage <= 0) savedFilterMaxPerPage = 25;
        if (allowedExportFormats == null || allowedExportFormats.isEmpty()) {
            allowedExportFormats = Set.of(ExportFormat.CSV, ExportFormat.XLSX, ExportFormat.PDF);
        } else {
            allowedExportFormats = Set.copyOf(allowedExportFormats);
        }
        if (availableDatePresets == null || availableDatePresets.isEmpty()) {
            availableDatePresets = List.of(DateRangePreset.values());
        } else {
            availableDatePresets = List.copyOf(availableDatePresets);
        }
    }

    public static QueryFrameworkSettings defaults() {
        return new QueryFrameworkSettings(
                20, 100, 20, 200, "Asia/Kolkata", 300L,
                50_000, 500, 24, 300, 25,
                Set.of(ExportFormat.CSV, ExportFormat.XLSX, ExportFormat.PDF),
                List.of(DateRangePreset.values())
        );
    }
}
