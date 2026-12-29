package com.lms.exam.admission.exception;

import org.springframework.http.HttpStatus;

public class AdmissionApiException extends RuntimeException {
    private final HttpStatus status;
    private final String code;

    public AdmissionApiException(HttpStatus status, String code, String message) {
        super(message);
        this.status = status;
        this.code = code;
    }

    public HttpStatus getStatus() { return status; }
    public String getCode() { return code; }

    public static AdmissionApiException badRequest(String msg) {
        return new AdmissionApiException(HttpStatus.BAD_REQUEST, "BAD_REQUEST", msg);
    }
    public static AdmissionApiException forbidden(String msg) {
        return new AdmissionApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", msg);
    }
    public static AdmissionApiException notFound(String msg) {
        return new AdmissionApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", msg);
    }
    public static AdmissionApiException conflict(String msg) {
        return new AdmissionApiException(HttpStatus.CONFLICT, "CONFLICT", msg);
    }
}
