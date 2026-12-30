package com.lms.exam.query;

import com.lms.exam.query.config.QueryFrameworkSettings;
import com.lms.exam.query.model.DateRangePreset;
import com.lms.exam.query.model.ExportFormat;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Set;

@Component
@ConfigurationProperties(prefix = "emums.query")
public class ExamQueryProperties {
    private int defaultPageSize = 20;
    private int maxPageSize = 100;
    private int maxActiveFilters = 20;
    private int maxSearchLength = 200;
    private String defaultTimezone = "Asia/Kolkata";
    private long searchDebounceMs = 300;
    private int maxExportRows = 50_000;
    private int asyncExportThresholdRows = 500;
    private int exportRetentionHours = 24;
    private int exportJobTimeoutSeconds = 300;
    private int savedFilterMaxPerPage = 25;

    public QueryFrameworkSettings toSettings() {
        return new QueryFrameworkSettings(
                defaultPageSize,
                maxPageSize,
                maxActiveFilters,
                maxSearchLength,
                defaultTimezone,
                searchDebounceMs,
                maxExportRows,
                asyncExportThresholdRows,
                exportRetentionHours,
                exportJobTimeoutSeconds,
                savedFilterMaxPerPage,
                Set.of(ExportFormat.CSV, ExportFormat.XLSX, ExportFormat.PDF),
                List.of(DateRangePreset.values())
        );
    }

    public int getDefaultPageSize() { return defaultPageSize; }
    public void setDefaultPageSize(int defaultPageSize) { this.defaultPageSize = defaultPageSize; }
    public int getMaxPageSize() { return maxPageSize; }
    public void setMaxPageSize(int maxPageSize) { this.maxPageSize = maxPageSize; }
    public int getMaxActiveFilters() { return maxActiveFilters; }
    public void setMaxActiveFilters(int maxActiveFilters) { this.maxActiveFilters = maxActiveFilters; }
    public int getMaxSearchLength() { return maxSearchLength; }
    public void setMaxSearchLength(int maxSearchLength) { this.maxSearchLength = maxSearchLength; }
    public String getDefaultTimezone() { return defaultTimezone; }
    public void setDefaultTimezone(String defaultTimezone) { this.defaultTimezone = defaultTimezone; }
    public long getSearchDebounceMs() { return searchDebounceMs; }
    public void setSearchDebounceMs(long searchDebounceMs) { this.searchDebounceMs = searchDebounceMs; }
    public int getMaxExportRows() { return maxExportRows; }
    public void setMaxExportRows(int maxExportRows) { this.maxExportRows = maxExportRows; }
    public int getAsyncExportThresholdRows() { return asyncExportThresholdRows; }
    public void setAsyncExportThresholdRows(int asyncExportThresholdRows) { this.asyncExportThresholdRows = asyncExportThresholdRows; }
    public int getExportRetentionHours() { return exportRetentionHours; }
    public void setExportRetentionHours(int exportRetentionHours) { this.exportRetentionHours = exportRetentionHours; }
    public int getExportJobTimeoutSeconds() { return exportJobTimeoutSeconds; }
    public void setExportJobTimeoutSeconds(int exportJobTimeoutSeconds) { this.exportJobTimeoutSeconds = exportJobTimeoutSeconds; }
    public int getSavedFilterMaxPerPage() { return savedFilterMaxPerPage; }
    public void setSavedFilterMaxPerPage(int savedFilterMaxPerPage) { this.savedFilterMaxPerPage = savedFilterMaxPerPage; }
}
