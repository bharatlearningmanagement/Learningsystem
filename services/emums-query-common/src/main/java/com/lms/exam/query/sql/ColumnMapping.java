package com.lms.exam.query.sql;

public record ColumnMapping(
        String field,
        String sqlExpression,
        SqlValueType valueType
) {
}
