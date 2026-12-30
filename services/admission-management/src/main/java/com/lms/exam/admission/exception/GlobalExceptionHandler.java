package com.lms.exam.admission.exception;

import com.lms.exam.query.validation.QueryValidationException;
import jakarta.persistence.OptimisticLockException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(AdmissionApiException.class)
    public ResponseEntity<Map<String, Object>> handleApi(AdmissionApiException ex) {
        return body(ex.getStatus(), ex.getCode(), ex.getMessage(), Map.of());
    }

    @ExceptionHandler(QueryValidationException.class)
    public ResponseEntity<Map<String, Object>> handleQueryValidation(QueryValidationException ex) {
        HttpStatus status = "EXPORT_FORBIDDEN".equals(ex.getCode()) ? HttpStatus.FORBIDDEN : HttpStatus.BAD_REQUEST;
        return body(status, ex.getCode(), ex.getMessage(), ex.getFieldErrors());
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, Object>> handleValidation(MethodArgumentNotValidException ex) {
        FieldError err = ex.getBindingResult().getFieldError();
        String msg = err == null ? "Validation failed" : err.getField() + ": " + err.getDefaultMessage();
        return body(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED", msg, Map.of());
    }

    @ExceptionHandler(OptimisticLockException.class)
    public ResponseEntity<Map<String, Object>> handleConflict(OptimisticLockException ex) {
        return body(HttpStatus.CONFLICT, "CONCURRENT_MODIFICATION",
                "Application was modified by another request. Please refresh and retry.", Map.of());
    }

    private ResponseEntity<Map<String, Object>> body(HttpStatus status, String code, String message, Map<String, String> fieldErrors) {
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("timestamp", Instant.now().toString());
        out.put("status", status.value());
        out.put("code", code);
        out.put("message", message);
        if (fieldErrors != null && !fieldErrors.isEmpty()) {
            out.put("fieldErrors", fieldErrors);
        }
        return ResponseEntity.status(status).body(out);
    }
}
