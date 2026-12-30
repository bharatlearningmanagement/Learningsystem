package com.lms.exam.query.metadata;

import com.lms.exam.query.config.QueryFrameworkSettings;
import com.lms.exam.query.model.DateRangePreset;
import com.lms.exam.query.model.ExportFormat;
import com.lms.exam.query.model.SortDirection;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class ResourceQuerySchema {
    private final String resourceKey;
    private final String title;
    private final String defaultSortField;
    private final SortDirection defaultSortDirection;
    private final boolean allowOrCombinator;
    private final Set<ExportFormat> allowedExportFormats;
    private final List<FieldMetadata> fields;
    private final Map<String, FieldMetadata> byField;

    public ResourceQuerySchema(
            String resourceKey,
            String title,
            String defaultSortField,
            SortDirection defaultSortDirection,
            boolean allowOrCombinator,
            Set<ExportFormat> allowedExportFormats,
            List<FieldMetadata> fields
    ) {
        this.resourceKey = resourceKey;
        this.title = title;
        this.defaultSortField = defaultSortField;
        this.defaultSortDirection = defaultSortDirection == null ? SortDirection.DESC : defaultSortDirection;
        this.allowOrCombinator = allowOrCombinator;
        this.allowedExportFormats = (allowedExportFormats == null || allowedExportFormats.isEmpty())
                ? Set.of(ExportFormat.CSV, ExportFormat.XLSX, ExportFormat.PDF)
                : Set.copyOf(allowedExportFormats);
        this.fields = List.copyOf(fields);
        Map<String, FieldMetadata> map = new LinkedHashMap<>();
        for (FieldMetadata f : fields) {
            map.put(f.field(), f);
        }
        this.byField = Map.copyOf(map);
    }

    public String resourceKey() { return resourceKey; }
    public String title() { return title; }
    public String defaultSortField() { return defaultSortField; }
    public SortDirection defaultSortDirection() { return defaultSortDirection; }
    public boolean allowOrCombinator() { return allowOrCombinator; }
    public Set<ExportFormat> allowedExportFormats() { return allowedExportFormats; }
    public List<FieldMetadata> fields() { return fields; }

    public FieldMetadata getField(String field) {
        return byField.get(field);
    }

    public List<FieldMetadata> visibleFields(Set<String> callerRoles) {
        return fields.stream().filter(f -> f.isVisibleTo(callerRoles)).toList();
    }

    public List<FieldMetadata> exportableFields(Set<String> callerRoles) {
        return fields.stream().filter(f -> f.isExportableBy(callerRoles)).toList();
    }

    public ResolvedFilterMetadataResponse toMetadataResponse(
            Set<String> callerRoles,
            QueryFrameworkSettings settings,
            boolean canExportAllAuthorised
    ) {
        List<FieldMetadata> visible = visibleFields(callerRoles).stream()
                .map(f -> new FieldMetadata(
                        f.field(), f.label(), f.type(), f.filterable(), f.searchable(), f.sortable(),
                        f.isExportableBy(callerRoles), f.dateRangeSupported(), f.operators(),
                        f.enumValues(), f.dropdownSource(), Set.of(), Set.of()
                ))
                .toList();
        List<String> exportCols = exportableFields(callerRoles).stream().map(FieldMetadata::field).toList();
        Set<ExportFormat> formats = settings.allowedExportFormats().stream()
                .filter(allowedExportFormats::contains)
                .collect(java.util.stream.Collectors.toUnmodifiableSet());
        List<DateRangePreset> presets = settings.availableDatePresets();
        return new ResolvedFilterMetadataResponse(
                resourceKey,
                title,
                defaultSortField,
                defaultSortDirection,
                allowOrCombinator,
                canExportAllAuthorised,
                formats,
                presets,
                settings.defaultPageSize(),
                settings.maxPageSize(),
                settings.maxActiveFilters(),
                settings.searchDebounceMs(),
                settings.maxExportRows(),
                settings.defaultTimezone(),
                visible,
                exportCols
        );
    }
}
