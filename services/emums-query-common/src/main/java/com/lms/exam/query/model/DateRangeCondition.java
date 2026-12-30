package com.lms.exam.query.model;

public record DateRangeCondition(
        String field,
        String from,
        String to,
        DateRangePreset preset,
        String timezone
) {
}
