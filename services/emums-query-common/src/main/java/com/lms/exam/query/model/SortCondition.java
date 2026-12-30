package com.lms.exam.query.model;

public record SortCondition(
        String field,
        SortDirection direction
) {
}
