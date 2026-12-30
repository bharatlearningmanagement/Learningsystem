package com.lms.exam.query.validation;

import java.util.Map;

public class QueryValidationException extends RuntimeException {
    private final String code;
    private final Map<String, String> fieldErrors;

    public QueryValidationException(String message) {
        this("INVALID_QUERY", message, Map.of());
    }

    public QueryValidationException(String code, String message, Map<String, String> fieldErrors) {
        super(message);
        this.code = code == null || code.isBlank() ? "INVALID_QUERY" : code;
        this.fieldErrors = fieldErrors == null ? Map.of() : Map.copyOf(fieldErrors);
    }

    public String getCode() {
        return code;
    }

    public Map<String, String> getFieldErrors() {
        return fieldErrors;
    }
}
