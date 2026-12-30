package com.lms.exam.query.model;

public record FilterCondition(
        String field,
        FilterOperator operator,
        Object value,
        Object valueTo
) {
}
