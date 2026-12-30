package com.lms.exam.query.metadata;

public record DropdownSource(
        String endpoint,
        String valueField,
        String labelField,
        String dependsOnField,
        String filterParam
) {
}
