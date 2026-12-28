package com.lms.exam.util;

import com.lms.exam.application.ApiException;

/**
 * Shared text normalization and validation helpers.
 */
public final class TextUtils {

    private TextUtils() {
    }

    public static String trimOrNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
    }

    public static String trimOptional(String value, int maxLength) {
        String trimmed = trimOrNull(value);
        if (trimmed == null) {
            return null;
        }
        return trimmed.length() > maxLength ? trimmed.substring(0, maxLength) : trimmed;
    }

    public static String requireText(String value, String fieldName) {
        String trimmed = trimOrNull(value);
        if (trimmed == null) {
            throw ApiException.badRequest(fieldName + " is required");
        }
        return trimmed;
    }
}
