package com.lms.exam.query.model;

import java.util.List;

public enum FilterOperator {
    EQUALS,
    NOT_EQUALS,
    CONTAINS,
    STARTS_WITH,
    ENDS_WITH,
    IS_EMPTY,
    IS_NOT_EMPTY,
    GREATER_THAN,
    GREATER_THAN_OR_EQUAL,
    LESS_THAN,
    LESS_THAN_OR_EQUAL,
    BETWEEN,
    BEFORE,
    AFTER,
    IN,
    TRUE,
    FALSE,
    IS_TRUE,
    IS_FALSE;

    public FilterOperator canonical() {
        if (this == IS_TRUE) return TRUE;
        if (this == IS_FALSE) return FALSE;
        return this;
    }

    public boolean requiresValue() {
        FilterOperator op = canonical();
        return op != IS_EMPTY && op != IS_NOT_EMPTY && op != TRUE && op != FALSE;
    }

    public static List<FilterOperator> defaultOperatorsFor(FilterDataType type) {
        return switch (type) {
            case TEXT -> List.of(EQUALS, NOT_EQUALS, CONTAINS, STARTS_WITH, ENDS_WITH, IS_EMPTY, IS_NOT_EMPTY);
            case NUMBER -> List.of(EQUALS, NOT_EQUALS, GREATER_THAN, GREATER_THAN_OR_EQUAL, LESS_THAN, LESS_THAN_OR_EQUAL, BETWEEN);
            case DATE, DATE_TIME -> List.of(EQUALS, BEFORE, AFTER, BETWEEN, IS_EMPTY, IS_NOT_EMPTY);
            case ENUM, REFERENCE -> List.of(EQUALS, NOT_EQUALS, IN);
            case BOOLEAN -> List.of(TRUE, FALSE);
        };
    }
}
