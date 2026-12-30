package com.lms.exam.query.model;

import java.util.List;

public record UnifiedQueryRequest(
        SearchCondition search,
        List<FilterCondition> filters,
        LogicalOperator combinator,
        DateRangeCondition dateRange,
        PaginationCondition pagination,
        List<SortCondition> sort
) {
    public static UnifiedQueryRequest empty() {
        return new UnifiedQueryRequest(null, List.of(), LogicalOperator.AND, null, null, List.of());
    }
}
