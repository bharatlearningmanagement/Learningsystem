package com.lms.exam.lms.exception;

import org.springframework.http.HttpStatus;

public class LmsApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public LmsApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }

    public static LmsApiException badRequest(String msg) {
        return new LmsApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", msg);
    }

    public static LmsApiException unauthorized(String msg) {
        return new LmsApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", msg);
    }

    public static LmsApiException forbidden(String msg) {
        return new LmsApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", msg);
    }

    public static LmsApiException accessDenied(String code, String msg) {
        return new LmsApiException(HttpStatus.FORBIDDEN, code, msg);
    }

    public static LmsApiException notFound(String msg) {
        return new LmsApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", msg);
    }

    public static LmsApiException conflict(String msg) {
        return new LmsApiException(HttpStatus.CONFLICT, "CONFLICT", msg);
    }

    public static LmsApiException serviceUnavailable(String msg) {
        return new LmsApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE", msg);
    }
}
