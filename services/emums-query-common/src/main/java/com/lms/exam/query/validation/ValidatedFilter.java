package com.lms.exam.query.validation;

import com.lms.exam.query.metadata.FieldMetadata;
import com.lms.exam.query.model.FilterOperator;

public record ValidatedFilter(
        FieldMetadata metadata,
        FilterOperator operator,
        Object typedValue,
        Object typedValueTo
) {
}
