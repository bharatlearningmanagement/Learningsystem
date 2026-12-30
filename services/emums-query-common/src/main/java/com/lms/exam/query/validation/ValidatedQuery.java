package com.lms.exam.query.validation;

import com.lms.exam.query.metadata.FieldMetadata;
import com.lms.exam.query.model.LogicalOperator;
import com.lms.exam.query.model.SortCondition;

import java.time.Instant;
import java.util.List;

public record ValidatedQuery(
        String normalizedSearchText,
        List<FieldMetadata> searchFields,
        List<ValidatedFilter> filters,
        LogicalOperator combinator,
        ValidatedDateRange dateRange,
        int page,
        int size,
        List<SortCondition> sortConditions,
        String queryDigest,
        Instant evaluatedAt
) {
    public boolean hasSearch() {
        return normalizedSearchText != null && !normalizedSearchText.isBlank() && !searchFields.isEmpty();
    }
}
