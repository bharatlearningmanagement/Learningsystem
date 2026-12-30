package com.lms.exam.query.sql;

import com.lms.exam.query.metadata.FieldMetadata;
import com.lms.exam.query.model.FilterOperator;
import com.lms.exam.query.model.LogicalOperator;
import com.lms.exam.query.model.SortCondition;
import com.lms.exam.query.model.SortDirection;
import com.lms.exam.query.validation.ValidatedDateRange;
import com.lms.exam.query.validation.ValidatedFilter;
import com.lms.exam.query.validation.ValidatedQuery;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * Evaluates a ValidatedQuery in-memory over pre-authorized/decrypted domain rows.
 * Guarantees identical search, filter, date-range, sorting, count, pagination, and export behavior
 * for resources whose sensitive columns are stored as randomized AES-GCM ciphertexts (e.g., auth_db.users).
 */
public final class InMemoryUnifiedQueryEvaluator {

    private InMemoryUnifiedQueryEvaluator() {}

    public static <T> List<T> filterAndSort(
            List<T> authorizedRows,
            ValidatedQuery query,
            BiFunction<T, String, Object> fieldExtractor,
            Function<T, String> tieBreakerIdExtractor
    ) {
        if (authorizedRows == null || authorizedRows.isEmpty()) {
            return List.of();
        }
        List<T> matched = new ArrayList<>();
        for (T row : authorizedRows) {
            if (matches(row, query, fieldExtractor)) {
                matched.add(row);
            }
        }
        Comparator<T> cmp = buildComparator(query.sortConditions(), fieldExtractor, tieBreakerIdExtractor);
        matched.sort(cmp);
        return matched;
    }

    public static <T> List<T> slicePage(List<T> sortedRows, int page, int size) {
        if (sortedRows == null || sortedRows.isEmpty()) return List.of();
        int fromIdx = page * size;
        if (fromIdx >= sortedRows.size()) return List.of();
        int toIdx = Math.min(sortedRows.size(), fromIdx + size);
        return sortedRows.subList(fromIdx, toIdx);
    }

    private static <T> boolean matches(T row, ValidatedQuery query, BiFunction<T, String, Object> extractor) {
        // 1. Search
        if (query.hasSearch()) {
            String needle = query.normalizedSearchText().toLowerCase(Locale.ROOT);
            boolean hit = false;
            for (FieldMetadata fm : query.searchFields()) {
                Object val = extractor.apply(row, fm.field());
                if (val != null && String.valueOf(val).toLowerCase(Locale.ROOT).contains(needle)) {
                    hit = true;
                    break;
                }
            }
            if (!hit) return false;
        }

        // 2. Field filters
        if (!query.filters().isEmpty()) {
            boolean isOr = query.combinator() == LogicalOperator.OR;
            boolean combined = !isOr;
            for (ValidatedFilter filter : query.filters()) {
                boolean itemMatch = matchesFilter(row, filter, extractor);
                if (isOr) {
                    if (itemMatch) {
                        combined = true;
                        break;
                    }
                } else {
                    if (!itemMatch) {
                        combined = false;
                        break;
                    }
                }
            }
            if (!combined) return false;
        }

        // 3. Date Range
        if (query.dateRange() != null) {
            return matchesDateRange(row, query.dateRange(), extractor);
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private static <T> boolean matchesFilter(T row, ValidatedFilter filter, BiFunction<T, String, Object> extractor) {
        Object raw = extractor.apply(row, filter.metadata().field());
        FilterOperator op = filter.operator().canonical();
        switch (op) {
            case IS_EMPTY:
                return raw == null || String.valueOf(raw).isBlank();
            case IS_NOT_EMPTY:
                return raw != null && !String.valueOf(raw).isBlank();
            case TRUE:
                return Boolean.TRUE.equals(toBoolean(raw));
            case FALSE:
                return Boolean.FALSE.equals(toBoolean(raw));
            default:
                break;
        }
        if (raw == null) return op == FilterOperator.NOT_EQUALS;

        String rawStr = String.valueOf(raw).trim();
        return switch (op) {
            case CONTAINS -> rawStr.toLowerCase(Locale.ROOT).contains(String.valueOf(filter.typedValue()).toLowerCase(Locale.ROOT));
            case STARTS_WITH -> rawStr.toLowerCase(Locale.ROOT).startsWith(String.valueOf(filter.typedValue()).toLowerCase(Locale.ROOT));
            case ENDS_WITH -> rawStr.toLowerCase(Locale.ROOT).endsWith(String.valueOf(filter.typedValue()).toLowerCase(Locale.ROOT));
            case EQUALS -> {
                if (filter.typedValueTo() instanceof Instant endExcl) {
                    Instant actual = toInstant(raw);
                    Instant start = (Instant) filter.typedValue();
                    yield actual != null && !actual.isBefore(start) && actual.isBefore(endExcl);
                }
                yield compareValues(raw, filter.typedValue()) == 0;
            }
            case NOT_EQUALS -> compareValues(raw, filter.typedValue()) != 0;
            case GREATER_THAN, AFTER -> compareValues(raw, filter.typedValue()) > 0;
            case GREATER_THAN_OR_EQUAL -> compareValues(raw, filter.typedValue()) >= 0;
            case LESS_THAN, BEFORE -> compareValues(raw, filter.typedValue()) < 0;
            case LESS_THAN_OR_EQUAL -> compareValues(raw, filter.typedValue()) <= 0;
            case BETWEEN -> compareValues(raw, filter.typedValue()) >= 0 && compareValues(raw, filter.typedValueTo()) <= 0;
            case IN -> {
                List<Object> targets = (List<Object>) filter.typedValue();
                yield targets.stream().anyMatch(t -> compareValues(raw, t) == 0);
            }
            default -> false;
        };
    }

    private static <T> boolean matchesDateRange(T row, ValidatedDateRange dr, BiFunction<T, String, Object> extractor) {
        Object raw = extractor.apply(row, dr.metadata().field());
        if (raw == null) return false;
        if (raw instanceof LocalDate ld) {
            if (dr.fromDate() != null && ld.isBefore(dr.fromDate())) return false;
            if (dr.toDate() != null && ld.isAfter(dr.toDate())) return false;
            return true;
        }
        Instant inst = toInstant(raw);
        if (inst == null) return false;
        if (dr.startInclusive() != null && inst.isBefore(dr.startInclusive())) return false;
        if (dr.endExclusive() != null && !inst.isBefore(dr.endExclusive())) return false;
        return true;
    }

    private static int compareValues(Object actual, Object target) {
        if (actual == null && target == null) return 0;
        if (actual == null) return -1;
        if (target == null) return 1;
        if (target instanceof BigDecimal tb) {
            BigDecimal ab = actual instanceof BigDecimal b ? b : new BigDecimal(String.valueOf(actual));
            return ab.compareTo(tb);
        }
        if (target instanceof Boolean tb) {
            Boolean ab = toBoolean(actual);
            return Boolean.compare(Boolean.TRUE.equals(ab), tb);
        }
        if (target instanceof Instant ti) {
            Instant ai = toInstant(actual);
            return ai == null ? -1 : ai.compareTo(ti);
        }
        if (target instanceof LocalDate tl) {
            LocalDate al = actual instanceof LocalDate d ? d : LocalDate.parse(String.valueOf(actual));
            return al.compareTo(tl);
        }
        if (target instanceof UUID tu) {
            UUID au = actual instanceof UUID u ? u : UUID.fromString(String.valueOf(actual));
            return au.compareTo(tu);
        }
        return String.valueOf(actual).compareToIgnoreCase(String.valueOf(target));
    }

    private static Boolean toBoolean(Object val) {
        if (val instanceof Boolean b) return b;
        if (val == null) return null;
        return Boolean.parseBoolean(String.valueOf(val));
    }

    private static Instant toInstant(Object val) {
        if (val instanceof Instant i) return i;
        if (val instanceof java.sql.Timestamp ts) return ts.toInstant();
        if (val instanceof java.time.OffsetDateTime odt) return odt.toInstant();
        if (val instanceof String s && !s.isBlank()) {
            try { return Instant.parse(s); } catch (Exception ignored) {}
        }
        return null;
    }

    private static <T> Comparator<T> buildComparator(
            List<SortCondition> sorts,
            BiFunction<T, String, Object> extractor,
            Function<T, String> tieBreakerIdExtractor
    ) {
        Comparator<T> cmp = (a, b) -> 0;
        for (SortCondition sort : sorts) {
            Comparator<T> next = (a, b) -> {
                Object va = extractor.apply(a, sort.field());
                Object vb = extractor.apply(b, sort.field());
                if (va == null && vb == null) return 0;
                if (va == null) return 1;
                if (vb == null) return -1;
                int c;
                if (va instanceof Number && vb instanceof Number) {
                    c = new BigDecimal(va.toString()).compareTo(new BigDecimal(vb.toString()));
                } else if (va instanceof Instant ia && vb instanceof Instant ib) {
                    c = ia.compareTo(ib);
                } else if (va instanceof LocalDate da && vb instanceof LocalDate db) {
                    c = da.compareTo(db);
                } else {
                    c = String.valueOf(va).compareToIgnoreCase(String.valueOf(vb));
                }
                return sort.direction() == SortDirection.DESC ? -c : c;
            };
            cmp = cmp.thenComparing(next);
        }
        if (tieBreakerIdExtractor != null) {
            boolean desc = !sorts.isEmpty() && sorts.get(sorts.size() - 1).direction() == SortDirection.DESC;
            cmp = cmp.thenComparing((a, b) -> {
                String ia = Objects.toString(tieBreakerIdExtractor.apply(a), "");
                String ib = Objects.toString(tieBreakerIdExtractor.apply(b), "");
                int c = ia.compareTo(ib);
                return desc ? -c : c;
            });
        }
        return cmp;
    }
}
