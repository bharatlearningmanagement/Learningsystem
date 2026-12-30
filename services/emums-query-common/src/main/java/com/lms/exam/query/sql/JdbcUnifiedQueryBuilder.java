package com.lms.exam.query.sql;

import com.lms.exam.query.metadata.FieldMetadata;
import com.lms.exam.query.model.FilterOperator;
import com.lms.exam.query.model.LogicalOperator;
import com.lms.exam.query.model.SortCondition;
import com.lms.exam.query.model.SortDirection;
import com.lms.exam.query.validation.QueryValidationException;
import com.lms.exam.query.validation.ValidatedDateRange;
import com.lms.exam.query.validation.ValidatedFilter;
import com.lms.exam.query.validation.ValidatedQuery;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

/**
 * Generates deterministic, SQL-injection-safe parameterized WHERE + ORDER BY clauses
 * from a validated UnifiedQuery using server-side column mappings only.
 */
public final class JdbcUnifiedQueryBuilder {

    public record BuiltSql(
            String whereClause,
            List<Object> params,
            String orderByClause
    ) {
    }

    public static BuiltSql build(
            ValidatedQuery query,
            Map<String, ColumnMapping> columnMappings,
            List<String> mandatoryWhereClauses,
            List<Object> mandatoryParams,
            String tieBreakerColumn
    ) {
        List<String> topClauses = new ArrayList<>();
        List<Object> params = new ArrayList<>();

        if (mandatoryWhereClauses != null && !mandatoryWhereClauses.isEmpty()) {
            topClauses.addAll(mandatoryWhereClauses);
        }
        if (mandatoryParams != null && !mandatoryParams.isEmpty()) {
            params.addAll(mandatoryParams);
        }

        // Dynamic user predicates combined using validated AND / OR
        List<String> dynamicClauses = new ArrayList<>();

        // 1. Global search
        if (query.hasSearch()) {
            String likePattern = "%" + escapeLike(query.normalizedSearchText().toLowerCase(Locale.ROOT)) + "%";
            List<String> searchBranches = new ArrayList<>();
            for (FieldMetadata fm : query.searchFields()) {
                ColumnMapping col = columnMappings.get(fm.field());
                if (col == null) continue;
                String expr = col.valueType() == SqlValueType.TEXT
                        ? col.sqlExpression()
                        : "CAST(" + col.sqlExpression() + " AS TEXT)";
                searchBranches.add("LOWER(COALESCE(" + expr + ", '')) LIKE ? ESCAPE '\\'");
                params.add(likePattern);
            }
            if (!searchBranches.isEmpty()) {
                dynamicClauses.add("(" + String.join(" OR ", searchBranches) + ")");
            }
        }

        // 2. Field filters
        List<String> fieldClauses = new ArrayList<>();
        for (ValidatedFilter filter : query.filters()) {
            ColumnMapping col = columnMappings.get(filter.metadata().field());
            if (col == null) {
                throw new QueryValidationException("Missing SQL column mapping for field: " + filter.metadata().field());
            }
            String clause = buildFilterClause(filter, col, params);
            if (clause != null && !clause.isBlank()) {
                fieldClauses.add(clause);
            }
        }
        if (!fieldClauses.isEmpty()) {
            String joiner = query.combinator() == LogicalOperator.OR ? " OR " : " AND ";
            dynamicClauses.add("(" + String.join(joiner, fieldClauses) + ")");
        }

        // 3. Independent Date Range (always ANDed with search + field filters)
        if (query.dateRange() != null) {
            ValidatedDateRange dr = query.dateRange();
            ColumnMapping col = columnMappings.get(dr.metadata().field());
            if (col == null) {
                throw new QueryValidationException("Missing SQL column mapping for date range field: " + dr.metadata().field());
            }
            String drClause = buildDateRangeClause(dr, col, params);
            if (drClause != null && !drClause.isBlank()) {
                dynamicClauses.add(drClause);
            }
        }

        if (!dynamicClauses.isEmpty()) {
            topClauses.addAll(dynamicClauses);
        }

        String whereSql = topClauses.isEmpty() ? "1=1" : String.join(" AND ", topClauses);

        // 4. Deterministic ORDER BY
        List<String> orderParts = new ArrayList<>();
        for (SortCondition sort : query.sortConditions()) {
            ColumnMapping col = columnMappings.get(sort.field());
            if (col == null) continue;
            String dir = sort.direction() == SortDirection.DESC ? "DESC" : "ASC";
            String expr = col.valueType() == SqlValueType.TEXT
                    ? "LOWER(" + col.sqlExpression() + ")"
                    : col.sqlExpression();
            orderParts.add(expr + " " + dir + " NULLS LAST");
        }
        if (tieBreakerColumn != null && !tieBreakerColumn.isBlank()) {
            String lastDir = query.sortConditions().isEmpty()
                    ? "DESC"
                    : (query.sortConditions().get(query.sortConditions().size() - 1).direction() == SortDirection.ASC ? "ASC" : "DESC");
            orderParts.add(tieBreakerColumn + " " + lastDir);
        }
        String orderBySql = orderParts.isEmpty() ? "" : String.join(", ", orderParts);

        return new BuiltSql(whereSql, List.copyOf(params), orderBySql);
    }

    private static String buildFilterClause(ValidatedFilter filter, ColumnMapping col, List<Object> params) {
        String expr = col.sqlExpression();
        FilterOperator op = filter.operator().canonical();
        return switch (op) {
            case IS_EMPTY -> col.valueType() == SqlValueType.TEXT
                    ? "(" + expr + " IS NULL OR BTRIM(" + expr + ") = '')"
                    : "(" + expr + " IS NULL)";
            case IS_NOT_EMPTY -> col.valueType() == SqlValueType.TEXT
                    ? "(" + expr + " IS NOT NULL AND BTRIM(" + expr + ") <> '')"
                    : "(" + expr + " IS NOT NULL)";
            case TRUE -> expr + " = TRUE";
            case FALSE -> expr + " = FALSE";
            case CONTAINS -> {
                params.add("%" + escapeLike(String.valueOf(filter.typedValue()).toLowerCase(Locale.ROOT)) + "%");
                yield "LOWER(COALESCE(" + expr + ", '')) LIKE ? ESCAPE '\\'";
            }
            case STARTS_WITH -> {
                params.add(escapeLike(String.valueOf(filter.typedValue()).toLowerCase(Locale.ROOT)) + "%");
                yield "LOWER(COALESCE(" + expr + ", '')) LIKE ? ESCAPE '\\'";
            }
            case ENDS_WITH -> {
                params.add("%" + escapeLike(String.valueOf(filter.typedValue()).toLowerCase(Locale.ROOT)));
                yield "LOWER(COALESCE(" + expr + ", '')) LIKE ? ESCAPE '\\'";
            }
            case EQUALS -> {
                if (col.valueType() == SqlValueType.TEXT) {
                    params.add(String.valueOf(filter.typedValue()).toLowerCase(Locale.ROOT));
                    yield "LOWER(" + expr + ") = ?";
                } else if (col.valueType() == SqlValueType.TIMESTAMPTZ && filter.typedValueTo() instanceof Instant endExcl) {
                    params.add(toSqlParam(filter.typedValue(), col.valueType()));
                    params.add(Timestamp.from(endExcl));
                    yield "(" + expr + " >= ? AND " + expr + " < ?)";
                } else {
                    params.add(toSqlParam(filter.typedValue(), col.valueType()));
                    yield expr + " = ?";
                }
            }
            case NOT_EQUALS -> {
                if (col.valueType() == SqlValueType.TEXT) {
                    params.add(String.valueOf(filter.typedValue()).toLowerCase(Locale.ROOT));
                    yield "(" + expr + " IS NULL OR LOWER(" + expr + ") <> ?)";
                } else {
                    params.add(toSqlParam(filter.typedValue(), col.valueType()));
                    yield "(" + expr + " IS NULL OR " + expr + " <> ?)";
                }
            }
            case GREATER_THAN, AFTER -> {
                params.add(toSqlParam(filter.typedValue(), col.valueType()));
                yield expr + " > ?";
            }
            case GREATER_THAN_OR_EQUAL -> {
                params.add(toSqlParam(filter.typedValue(), col.valueType()));
                yield expr + " >= ?";
            }
            case LESS_THAN, BEFORE -> {
                params.add(toSqlParam(filter.typedValue(), col.valueType()));
                yield expr + " < ?";
            }
            case LESS_THAN_OR_EQUAL -> {
                params.add(toSqlParam(filter.typedValue(), col.valueType()));
                yield expr + " <= ?";
            }
            case BETWEEN -> {
                params.add(toSqlParam(filter.typedValue(), col.valueType()));
                params.add(toSqlParam(filter.typedValueTo(), col.valueType()));
                yield "(" + expr + " >= ? AND " + expr + " <= ?)";
            }
            case IN -> {
                @SuppressWarnings("unchecked")
                List<Object> values = (List<Object>) filter.typedValue();
                List<String> placeholders = new ArrayList<>(values.size());
                for (Object v : values) {
                    if (col.valueType() == SqlValueType.TEXT) {
                        params.add(String.valueOf(v).toLowerCase(Locale.ROOT));
                    } else {
                        params.add(toSqlParam(v, col.valueType()));
                    }
                    placeholders.add("?");
                }
                String lhs = col.valueType() == SqlValueType.TEXT ? "LOWER(" + expr + ")" : expr;
                yield lhs + " IN (" + String.join(", ", placeholders) + ")";
            }
            default -> throw new QueryValidationException("Unsupported SQL filter operator: " + op);
        };
    }

    private static String buildDateRangeClause(ValidatedDateRange dr, ColumnMapping col, List<Object> params) {
        String expr = col.sqlExpression();
        List<String> parts = new ArrayList<>();
        if (col.valueType() == SqlValueType.LOCAL_DATE) {
            if (dr.fromDate() != null) {
                parts.add(expr + " >= ?");
                params.add(Date.valueOf(dr.fromDate()));
            }
            if (dr.toDate() != null) {
                parts.add(expr + " <= ?");
                params.add(Date.valueOf(dr.toDate()));
            }
        } else {
            if (dr.startInclusive() != null) {
                parts.add(expr + " >= ?");
                params.add(Timestamp.from(dr.startInclusive()));
            }
            if (dr.endExclusive() != null) {
                parts.add(expr + " < ?");
                params.add(Timestamp.from(dr.endExclusive()));
            }
        }
        return parts.isEmpty() ? "" : "(" + String.join(" AND ", parts) + ")";
    }

    public static Object toSqlParam(Object value, SqlValueType targetType) {
        if (value == null) return null;
        return switch (targetType) {
            case TEXT -> String.valueOf(value);
            case UUID -> value instanceof UUID u ? u : UUID.fromString(String.valueOf(value));
            case INTEGER -> value instanceof BigDecimal bd ? bd.intValue() : Integer.parseInt(String.valueOf(value));
            case LONG -> value instanceof BigDecimal bd ? bd.longValue() : Long.parseLong(String.valueOf(value));
            case DECIMAL -> value instanceof BigDecimal bd ? bd : new BigDecimal(String.valueOf(value));
            case BOOLEAN -> value instanceof Boolean b ? b : Boolean.parseBoolean(String.valueOf(value));
            case LOCAL_DATE -> value instanceof LocalDate ld ? Date.valueOf(ld) : Date.valueOf(String.valueOf(value));
            case TIMESTAMPTZ -> value instanceof Instant inst ? Timestamp.from(inst) : Timestamp.from(Instant.parse(String.valueOf(value)));
        };
    }

    public static String escapeLike(String raw) {
        return raw.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
}
