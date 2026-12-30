package com.lms.exam.query.validation;

import com.lms.exam.query.config.QueryFrameworkSettings;
import com.lms.exam.query.metadata.FieldMetadata;
import com.lms.exam.query.metadata.ResourceQuerySchema;
import com.lms.exam.query.model.*;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.*;
import java.time.format.DateTimeParseException;
import java.util.*;

/**
 * Authoritative request validator shared by all EMUMS microservices.
 * Enforces field allowlists, role visibility, operator compatibility, data types,
 * timezone-aware date range bounds, pagination bounds, sort allowlists, and export columns.
 */
public final class UnifiedQueryValidator {

    private final Clock clock;

    public UnifiedQueryValidator() {
        this(Clock.systemUTC());
    }

    public UnifiedQueryValidator(Clock clock) {
        this.clock = clock == null ? Clock.systemUTC() : clock;
    }

    public ValidatedQuery validateQuery(
            UnifiedQueryRequest rawRequest,
            ResourceQuerySchema schema,
            Set<String> callerRoles,
            QueryFrameworkSettings settings
    ) {
        QueryFrameworkSettings cfg = settings == null ? QueryFrameworkSettings.defaults() : settings;
        UnifiedQueryRequest req = rawRequest == null ? UnifiedQueryRequest.empty() : rawRequest;
        Map<String, String> errors = new LinkedHashMap<>();

        // 1. Search
        String normalizedSearch = "";
        List<FieldMetadata> searchFields = List.of();
        if (req.search() != null && req.search().hasText()) {
            normalizedSearch = req.search().normalizedText();
            if (normalizedSearch.length() > cfg.maxSearchLength()) {
                errors.put("search.text", "Search text exceeds maximum length of " + cfg.maxSearchLength());
            }
            List<FieldMetadata> visibleSearchable = schema.visibleFields(callerRoles).stream()
                    .filter(FieldMetadata::searchable)
                    .toList();
            if (req.search().fields() == null || req.search().fields().isEmpty()) {
                searchFields = visibleSearchable;
            } else {
                List<FieldMetadata> requested = new ArrayList<>();
                for (String fName : req.search().fields()) {
                    FieldMetadata fm = schema.getField(fName);
                    if (fm == null || !fm.isVisibleTo(callerRoles) || !fm.searchable()) {
                        errors.put("search.fields." + fName, "Field is not searchable or not authorised: " + fName);
                    } else {
                        requested.add(fm);
                    }
                }
                searchFields = List.copyOf(requested);
            }
            if (searchFields.isEmpty() && !errors.containsKey("search.text")) {
                errors.put("search", "No searchable fields are available for this resource");
            }
        }

        // 2. Combinator
        LogicalOperator combinator = req.combinator() == null ? LogicalOperator.AND : req.combinator();
        if (combinator == LogicalOperator.OR && !schema.allowOrCombinator()) {
            errors.put("combinator", "OR filter combination is not permitted on " + schema.resourceKey());
        }

        // 3. Field Filters
        List<FilterCondition> rawFilters = req.filters() == null ? List.of() : req.filters();
        if (rawFilters.size() > cfg.maxActiveFilters()) {
            errors.put("filters", "At most " + cfg.maxActiveFilters() + " filters can be active at once");
        }
        List<ValidatedFilter> validatedFilters = new ArrayList<>();
        for (int i = 0; i < rawFilters.size(); i++) {
            FilterCondition fc = rawFilters.get(i);
            String prefix = "filters[" + i + "]";
            if (fc == null || fc.field() == null || fc.field().isBlank()) {
                errors.put(prefix + ".field", "Filter field is required");
                continue;
            }
            FieldMetadata fm = schema.getField(fc.field());
            if (fm == null || !fm.isVisibleTo(callerRoles) || !fm.filterable()) {
                errors.put(prefix + ".field", "Filter field is not supported or not authorised: " + fc.field());
                continue;
            }
            if (fc.operator() == null) {
                errors.put(prefix + ".operator", "Filter operator is required");
                continue;
            }
            FilterOperator op = fc.operator().canonical();
            boolean opAllowed = fm.operators().stream().map(FilterOperator::canonical).anyMatch(allowed -> allowed == op);
            if (!opAllowed) {
                errors.put(prefix + ".operator", "Operator " + fc.operator() + " is not supported for field " + fc.field());
                continue;
            }
            try {
                ValidatedFilter vf = parseFilterValues(fm, op, fc, cfg.defaultTimezone());
                validatedFilters.add(vf);
            } catch (IllegalArgumentException ex) {
                errors.put(prefix, ex.getMessage());
            }
        }

        // 4. Date Range
        ValidatedDateRange validatedDateRange = null;
        if (req.dateRange() != null && hasDateRangeContent(req.dateRange())) {
            try {
                validatedDateRange = validateDateRange(req.dateRange(), schema, callerRoles, cfg);
            } catch (IllegalArgumentException ex) {
                errors.put("dateRange", ex.getMessage());
            }
        }

        // 5. Pagination
        int page = 0;
        int size = cfg.defaultPageSize();
        if (req.pagination() != null) {
            if (req.pagination().page() != null) {
                page = req.pagination().page();
                if (page < 0) {
                    errors.put("pagination.page", "Page index must be >= 0");
                }
            }
            if (req.pagination().size() != null) {
                size = req.pagination().size();
                if (size < 1 || size > cfg.maxPageSize()) {
                    errors.put("pagination.size", "Page size must be between 1 and " + cfg.maxPageSize());
                }
            }
        }

        // 6. Sorting
        List<SortCondition> sortList = new ArrayList<>();
        if (req.sort() != null && !req.sort().isEmpty()) {
            for (int i = 0; i < req.sort().size(); i++) {
                SortCondition sc = req.sort().get(i);
                if (sc == null || sc.field() == null || sc.field().isBlank()) {
                    errors.put("sort[" + i + "].field", "Sort field is required");
                    continue;
                }
                FieldMetadata fm = schema.getField(sc.field());
                if (fm == null || !fm.isVisibleTo(callerRoles) || !fm.sortable()) {
                    errors.put("sort[" + i + "].field", "Sort field is not supported or not authorised: " + sc.field());
                    continue;
                }
                SortDirection dir = sc.direction() == null ? SortDirection.ASC : sc.direction();
                sortList.add(new SortCondition(fm.field(), dir));
            }
        } else if (schema.defaultSortField() != null && !schema.defaultSortField().isBlank()) {
            FieldMetadata defaultSort = schema.getField(schema.defaultSortField());
            if (defaultSort != null && defaultSort.isVisibleTo(callerRoles) && defaultSort.sortable()) {
                sortList.add(new SortCondition(defaultSort.field(), schema.defaultSortDirection()));
            }
        }

        if (!errors.isEmpty()) {
            throw new QueryValidationException("INVALID_QUERY", "Unified query validation failed", errors);
        }

        Instant evaluatedAt = Instant.now(clock);
        String digest = computeDigest(schema.resourceKey(), normalizedSearch, searchFields, validatedFilters, combinator, validatedDateRange, sortList);
        return new ValidatedQuery(
                normalizedSearch,
                searchFields,
                List.copyOf(validatedFilters),
                combinator,
                validatedDateRange,
                page,
                size,
                List.copyOf(sortList),
                digest,
                evaluatedAt
        );
    }

    public ValidatedExport validateExport(
            ExportRequest rawExport,
            ResourceQuerySchema schema,
            Set<String> callerRoles,
            QueryFrameworkSettings settings,
            boolean canExportAllAuthorised
    ) {
        QueryFrameworkSettings cfg = settings == null ? QueryFrameworkSettings.defaults() : settings;
        Map<String, String> errors = new LinkedHashMap<>();
        if (rawExport == null) {
            throw new QueryValidationException("INVALID_EXPORT", "Export request body is required", Map.of("export", "Request body required"));
        }

        ExportFormat format = rawExport.format() == null ? ExportFormat.CSV : rawExport.format();
        if (!cfg.allowedExportFormats().contains(format) || !schema.allowedExportFormats().contains(format)) {
            errors.put("format", "Export format " + format + " is not enabled");
        }

        ExportScope scope = rawExport.scope() == null ? ExportScope.ALL_FILTERED : rawExport.scope();
        if (scope == ExportScope.ALL_AUTHORISED && !canExportAllAuthorised) {
            throw new QueryValidationException("EXPORT_FORBIDDEN", "ALL_AUTHORISED export requires elevated export permission", Map.of("scope", "Not permitted"));
        }

        List<String> selectedIds = rawExport.selectedIds() == null ? List.of() : rawExport.selectedIds().stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .filter(s -> !s.isBlank())
                .distinct()
                .toList();
        if (scope == ExportScope.SELECTED) {
            if (selectedIds.isEmpty()) {
                errors.put("selectedIds", "selectedIds must not be empty when scope is SELECTED");
            } else if (selectedIds.size() > cfg.maxExportRows()) {
                errors.put("selectedIds", "Cannot export more than " + cfg.maxExportRows() + " selected records");
            }
        }

        List<FieldMetadata> exportCols;
        List<FieldMetadata> allowedExportCols = schema.exportableFields(callerRoles);
        if (allowedExportCols.isEmpty()) {
            throw new QueryValidationException("EXPORT_FORBIDDEN", "No exportable fields are permitted for caller role", Map.of("columns", "Export denied"));
        }
        if (rawExport.columns() == null || rawExport.columns().isEmpty()) {
            exportCols = allowedExportCols;
        } else {
            List<FieldMetadata> selectedCols = new ArrayList<>();
            for (String col : rawExport.columns()) {
                FieldMetadata fm = schema.getField(col);
                if (fm == null || !fm.isExportableBy(callerRoles)) {
                    errors.put("columns." + col, "Column is not exportable or not authorised: " + col);
                } else {
                    selectedCols.add(fm);
                }
            }
            exportCols = List.copyOf(selectedCols);
        }

        if (!errors.isEmpty()) {
            throw new QueryValidationException("INVALID_EXPORT", "Export validation failed", errors);
        }

        UnifiedQueryRequest effectiveQuery = scope == ExportScope.ALL_AUTHORISED
                ? new UnifiedQueryRequest(null, List.of(), LogicalOperator.AND, null,
                        rawExport.query() != null ? rawExport.query().pagination() : null,
                        rawExport.query() != null ? rawExport.query().sort() : List.of())
                : rawExport.query();

        ValidatedQuery validatedQuery = validateQuery(effectiveQuery, schema, callerRoles, cfg);
        boolean async = Boolean.TRUE.equals(rawExport.async());
        return new ValidatedExport(format, scope, validatedQuery, exportCols, selectedIds, async);
    }

    private ValidatedFilter parseFilterValues(
            FieldMetadata fm,
            FilterOperator op,
            FilterCondition fc,
            String defaultTimezone
    ) {
        if (!op.requiresValue()) {
            return new ValidatedFilter(fm, op, null, null);
        }
        ZoneId zoneId = ZoneId.of(defaultTimezone);
        if (op == FilterOperator.IN) {
            List<Object> rawItems = extractList(fc.value());
            if (rawItems.isEmpty()) {
                throw new IllegalArgumentException("IN operator requires a non-empty list of values for " + fm.field());
            }
            List<Object> typed = new ArrayList<>(rawItems.size());
            for (Object item : rawItems) {
                typed.add(parseSingleValue(fm, item, FilterOperator.EQUALS, zoneId, false));
            }
            return new ValidatedFilter(fm, op, List.copyOf(typed), null);
        }
        if (op == FilterOperator.BETWEEN) {
            Object rawLow = fc.value();
            Object rawHigh = fc.valueTo();
            if (rawHigh == null && rawLow instanceof List<?> list && list.size() == 2) {
                rawLow = list.get(0);
                rawHigh = list.get(1);
            } else if (rawHigh == null && rawLow instanceof String s && s.contains(",")) {
                String[] parts = s.split(",", 2);
                rawLow = parts[0].trim();
                rawHigh = parts[1].trim();
            }
            if (rawLow == null || rawHigh == null) {
                throw new IllegalArgumentException("BETWEEN operator requires both lower and upper bounds for " + fm.field());
            }
            Object low = parseSingleValue(fm, rawLow, FilterOperator.GREATER_THAN_OR_EQUAL, zoneId, false);
            Object high = parseSingleValue(fm, rawHigh, FilterOperator.LESS_THAN_OR_EQUAL, zoneId, true);
            verifyBoundsOrder(fm.field(), low, high);
            return new ValidatedFilter(fm, op, low, high);
        }
        if (fc.value() == null || (fc.value() instanceof String s && s.isBlank())) {
            throw new IllegalArgumentException("Value is required for operator " + op + " on field " + fm.field());
        }
        if (fm.type() == FilterDataType.DATE_TIME && op == FilterOperator.EQUALS) {
            String rawText = String.valueOf(fc.value()).trim();
            if (tryParseInstant(rawText) == null) {
                LocalDate day = parseDate(rawText, fm.field(), zoneId);
                return new ValidatedFilter(fm, op,
                        day.atStartOfDay(zoneId).toInstant(),
                        day.plusDays(1).atStartOfDay(zoneId).toInstant());
            }
        }
        Object typed = parseSingleValue(fm, fc.value(), op, zoneId, false);
        return new ValidatedFilter(fm, op, typed, null);
    }

    private Object parseSingleValue(
            FieldMetadata fm,
            Object raw,
            FilterOperator op,
            ZoneId zoneId,
            boolean isUpperBound
    ) {
        if (raw == null) {
            throw new IllegalArgumentException("Null filter value for field " + fm.field());
        }
        String text = String.valueOf(raw).trim();
        return switch (fm.type()) {
            case TEXT -> text;
            case NUMBER -> {
                try {
                    yield new BigDecimal(text);
                } catch (NumberFormatException ex) {
                    throw new IllegalArgumentException("Invalid numeric value '" + text + "' for field " + fm.field());
                }
            }
            case BOOLEAN -> {
                if (!"true".equalsIgnoreCase(text) && !"false".equalsIgnoreCase(text)) {
                    throw new IllegalArgumentException("Invalid boolean value '" + text + "' for field " + fm.field());
                }
                yield Boolean.parseBoolean(text);
            }
            case ENUM -> {
                if (!fm.enumValues().isEmpty()) {
                    Optional<String> matched = fm.enumValues().stream()
                            .filter(v -> v.equalsIgnoreCase(text))
                            .findFirst();
                    if (matched.isEmpty()) {
                        throw new IllegalArgumentException("Invalid enum value '" + text + "' for field " + fm.field());
                    }
                    yield matched.get();
                }
                yield text.toUpperCase(Locale.ROOT);
            }
            case REFERENCE -> {
                try {
                    yield UUID.fromString(text);
                } catch (IllegalArgumentException ex) {
                    throw new IllegalArgumentException("Invalid UUID reference '" + text + "' for field " + fm.field());
                }
            }
            case DATE -> parseDate(text, fm.field(), zoneId);
            case DATE_TIME -> parseInstantBound(text, fm.field(), zoneId, isUpperBound || op == FilterOperator.AFTER);
        };
    }

    @SuppressWarnings("unchecked")
    private void verifyBoundsOrder(String field, Object low, Object high) {
        if (low instanceof Comparable c1 && high != null && low.getClass().equals(high.getClass())) {
            if (c1.compareTo(high) > 0) {
                throw new IllegalArgumentException("Lower bound must be <= upper bound for BETWEEN on field " + field);
            }
        }
    }

    private List<Object> extractList(Object val) {
        if (val == null) return List.of();
        if (val instanceof Collection<?> col) {
            List<Object> out = new ArrayList<>();
            for (Object o : col) {
                if (o != null && !String.valueOf(o).isBlank()) out.add(o);
            }
            return out;
        }
        String str = String.valueOf(val).trim();
        if (str.isBlank()) return List.of();
        List<Object> out = new ArrayList<>();
        for (String part : str.split(",")) {
            String trimmed = part.trim();
            if (!trimmed.isBlank()) out.add(trimmed);
        }
        return out;
    }

    private boolean hasDateRangeContent(DateRangeCondition dr) {
        return (dr.field() != null && !dr.field().isBlank())
                || (dr.from() != null && !dr.from().isBlank())
                || (dr.to() != null && !dr.to().isBlank())
                || (dr.preset() != null && dr.preset() != DateRangePreset.CUSTOM);
    }

    private ValidatedDateRange validateDateRange(
            DateRangeCondition dr,
            ResourceQuerySchema schema,
            Set<String> callerRoles,
            QueryFrameworkSettings cfg
    ) {
        if (dr.field() == null || dr.field().isBlank()) {
            throw new IllegalArgumentException("Date range field is required");
        }
        FieldMetadata fm = schema.getField(dr.field());
        if (fm == null || !fm.isVisibleTo(callerRoles) || !fm.dateRangeSupported()) {
            throw new IllegalArgumentException("Date range is not supported or not authorised for field: " + dr.field());
        }
        String tz = (dr.timezone() == null || dr.timezone().isBlank()) ? cfg.defaultTimezone() : dr.timezone().trim();
        ZoneId zoneId;
        try {
            zoneId = ZoneId.of(tz);
        } catch (DateTimeException ex) {
            throw new IllegalArgumentException("Invalid timezone: " + tz);
        }

        DateRangePreset preset = dr.preset() == null ? DateRangePreset.CUSTOM : dr.preset();
        if (!cfg.availableDatePresets().contains(preset)) {
            throw new IllegalArgumentException("Date preset is not permitted: " + preset);
        }

        LocalDate today = LocalDate.now(clock.withZone(zoneId));
        LocalDate fromDate = null;
        LocalDate toDate = null;
        Instant startInclusive = null;
        Instant endExclusive = null;

        switch (preset) {
            case TODAY -> {
                fromDate = today;
                toDate = today;
            }
            case YESTERDAY -> {
                fromDate = today.minusDays(1);
                toDate = today.minusDays(1);
            }
            case LAST_7_DAYS -> {
                fromDate = today.minusDays(6);
                toDate = today;
            }
            case LAST_30_DAYS -> {
                fromDate = today.minusDays(29);
                toDate = today;
            }
            case THIS_MONTH -> {
                fromDate = today.withDayOfMonth(1);
                toDate = today;
            }
            case LAST_MONTH -> {
                LocalDate firstOfThisMonth = today.withDayOfMonth(1);
                fromDate = firstOfThisMonth.minusMonths(1);
                toDate = firstOfThisMonth.minusDays(1);
            }
            case THIS_YEAR -> {
                fromDate = today.withDayOfYear(1);
                toDate = today;
            }
            case CUSTOM -> {
                boolean hasFrom = dr.from() != null && !dr.from().isBlank();
                boolean hasTo = dr.to() != null && !dr.to().isBlank();
                if (!hasFrom && !hasTo) {
                    throw new IllegalArgumentException("Custom date range requires fromDate and/or toDate");
                }
                if (hasFrom) {
                    Instant explicitFrom = tryParseInstant(dr.from().trim());
                    if (explicitFrom != null) {
                        startInclusive = explicitFrom;
                        fromDate = explicitFrom.atZone(zoneId).toLocalDate();
                    } else {
                        fromDate = parseDate(dr.from().trim(), "dateRange.from", zoneId);
                        startInclusive = fromDate.atStartOfDay(zoneId).toInstant();
                    }
                }
                if (hasTo) {
                    Instant explicitTo = tryParseInstant(dr.to().trim());
                    if (explicitTo != null) {
                        endExclusive = explicitTo;
                        toDate = explicitTo.atZone(zoneId).toLocalDate();
                    } else {
                        toDate = parseDate(dr.to().trim(), "dateRange.to", zoneId);
                        endExclusive = toDate.plusDays(1).atStartOfDay(zoneId).toInstant();
                    }
                }
                if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
                    throw new IllegalArgumentException("From date must be on or before To date");
                }
                if (startInclusive != null && endExclusive != null && !startInclusive.isBefore(endExclusive)) {
                    throw new IllegalArgumentException("Start timestamp must be before end timestamp");
                }
                return new ValidatedDateRange(fm, preset, fromDate, toDate, startInclusive, endExclusive, zoneId);
            }
        }

        startInclusive = fromDate.atStartOfDay(zoneId).toInstant();
        endExclusive = toDate.plusDays(1).atStartOfDay(zoneId).toInstant();
        return new ValidatedDateRange(fm, preset, fromDate, toDate, startInclusive, endExclusive, zoneId);
    }

    private LocalDate parseDate(String text, String fieldName, ZoneId zoneId) {
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException ex) {
            Instant inst = tryParseInstant(text);
            if (inst != null) {
                return inst.atZone(zoneId).toLocalDate();
            }
            throw new IllegalArgumentException("Invalid ISO date (expected YYYY-MM-DD) for " + fieldName + ": " + text);
        }
    }

    private Instant parseInstantBound(String text, String fieldName, ZoneId zoneId, boolean exclusiveEndOfDay) {
        Instant inst = tryParseInstant(text);
        if (inst != null) return inst;
        try {
            LocalDate d = LocalDate.parse(text);
            return exclusiveEndOfDay
                    ? d.plusDays(1).atStartOfDay(zoneId).toInstant()
                    : d.atStartOfDay(zoneId).toInstant();
        } catch (DateTimeParseException ex) {
            throw new IllegalArgumentException("Invalid date/timestamp '" + text + "' for field " + fieldName);
        }
    }

    private Instant tryParseInstant(String text) {
        try {
            return Instant.parse(text);
        } catch (DateTimeParseException ignored) {
        }
        try {
            return OffsetDateTime.parse(text).toInstant();
        } catch (DateTimeParseException ignored) {
        }
        return null;
    }

    private String computeDigest(
            String resourceKey,
            String normalizedSearch,
            List<FieldMetadata> searchFields,
            List<ValidatedFilter> filters,
            LogicalOperator combinator,
            ValidatedDateRange dateRange,
            List<SortCondition> sorts
    ) {
        StringBuilder sb = new StringBuilder();
        sb.append(resourceKey).append('|')
                .append(normalizedSearch).append('|')
                .append(searchFields.stream().map(FieldMetadata::field).sorted().toList()).append('|')
                .append(combinator).append('|');
        for (ValidatedFilter f : filters) {
            sb.append(f.metadata().field()).append(':')
                    .append(f.operator()).append(':')
                    .append(f.typedValue()).append(':')
                    .append(f.typedValueTo()).append(';');
        }
        if (dateRange != null) {
            sb.append("DR:").append(dateRange.metadata().field()).append(':')
                    .append(dateRange.preset()).append(':')
                    .append(dateRange.startInclusive()).append(':')
                    .append(dateRange.endExclusive()).append('|');
        }
        for (SortCondition s : sorts) {
            sb.append("S:").append(s.field()).append(':').append(s.direction()).append(';');
        }
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder(hash.length * 2);
            for (byte b : hash) {
                hex.append(Character.forDigit((b >>> 4) & 0xF, 16));
                hex.append(Character.forDigit(b & 0xF, 16));
            }
            return hex.toString();
        } catch (Exception ex) {
            return Integer.toHexString(sb.toString().hashCode());
        }
    }
}
