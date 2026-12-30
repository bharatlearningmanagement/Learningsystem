package com.lms.exam.query.model;

import java.util.List;

public record SearchCondition(
        String text,
        List<String> fields
) {
    public String normalizedText() {
        if (text == null) return "";
        String trimmed = text.trim().replaceAll("\\s+", " ");
        return trimmed;
    }

    public boolean hasText() {
        return !normalizedText().isBlank();
    }
}
