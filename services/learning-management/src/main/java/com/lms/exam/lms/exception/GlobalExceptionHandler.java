package com.lms.exam.lms.exception;

import jakarta.persistence.OptimisticLockException;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(LmsApiException.class)
    public ResponseEntity<Map<String, Object>> handleApi(LmsApiException ex) {
        return body(ex.getStatus(), ex.getCode(), ex.getMessage(), Map.of());
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, Object>> handleAccessDenied(AccessDeniedException ex) {
        return body(HttpStatus.FORBIDDEN, "FORBIDDEN", "You do not have permission to perform this action.", Map.of());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> fieldErrors = new LinkedHashMap<>();
        for (FieldError err : ex.getBindingResult().getFieldErrors()) {
            fieldErrors.put(err.getField(), err.getDefaultMessage() == null ? "Invalid value" : err.getDefaultMessage());
        }
        FieldError first = ex.getBindingResult().getFieldError();
        String msg = first == null ? "Validation failed" : first.getField() + ": " + first.getDefaultMessage();
        return body(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", msg, fieldErrors);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<Map<String, Object>> handleUploadLimit(MaxUploadSizeExceededException ex) {
        return body(HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE", "Uploaded file exceeds the configured LMS size limit.", Map.of());
    }

    @ExceptionHandler(OptimisticLockException.class)
    public ResponseEntity<Map<String, Object>> handleConflict(OptimisticLockException ex) {
        return body(HttpStatus.CONFLICT, "CONCURRENT_MODIFICATION",
                "This record was modified by another request. Please refresh and retry.", Map.of());
    }

    private ResponseEntity<Map<String, Object>> body(HttpStatus status, String code, String message, Map<String, String> fieldErrors) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("timestamp", Instant.now().toString());
        out.put("status", status.value());
        out.put("code", code);
        out.put("detail", message);
        out.put("message", message);
        String corr = MDC.get("correlationId");
        if (corr != null) {
            out.put("correlationId", corr);
        }
        if (fieldErrors != null && !fieldErrors.isEmpty()) {
            out.put("fieldErrors", fieldErrors);
        }
        return ResponseEntity.status(status).body(out);
    }
}
