package com.lms.exam.auth.exception;



import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.*;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;

@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    // 1. Errors you throw on purpose
    @ExceptionHandler(ApiException.class)
    public ProblemDetail handleApi(ApiException ex) {
        log.warn("Business error: {} - {}", ex.getCode(), ex.getMessage());
        return problem(ex.getStatus(), ex.getCode(), ex.getMessage());
    }

    // 2. @Valid failures on request bodies
    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getBindingResult().getFieldErrors()
          .forEach(f -> errors.putIfAbsent(f.getField(), f.getDefaultMessage()));
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, "Validation failed");
        pd.setProperty("fieldErrors", errors);
        return ResponseEntity.badRequest().body(pd);
    }

    // 3. Broken JSON, wrong types, invalid enum value such as an unknown role
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex, HttpHeaders headers,
            HttpStatusCode status, WebRequest request) {
        return ResponseEntity.badRequest().body(
            problem(HttpStatus.BAD_REQUEST, ErrorCode.MALFORMED_REQUEST, "Malformed or unreadable request body"));
    }

    // 4. Validation on path or query parameters
    @ExceptionHandler(ConstraintViolationException.class)
    public ProblemDetail handleConstraint(ConstraintViolationException ex) {
        Map<String, String> errors = new LinkedHashMap<>();
        ex.getConstraintViolations().forEach(v ->
            errors.putIfAbsent(v.getPropertyPath().toString(), v.getMessage()));
        ProblemDetail pd = problem(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, "Validation failed");
        pd.setProperty("fieldErrors", errors);
        return pd;
    }

    // 5. Database constraint violations, for example two simultaneous registrations
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrity(DataIntegrityViolationException ex) {
        log.warn("Data integrity violation", ex);   // full detail in the log only
        return problem(HttpStatus.CONFLICT, ErrorCode.DATA_CONFLICT,
                "The request conflicts with existing data");
    }

    // 6. Security exceptions. They MUST be handled here, otherwise step 7 turns them into 500.
    @ExceptionHandler(AccessDeniedException.class)
    public ProblemDetail handleDenied(AccessDeniedException ex) {
        return problem(HttpStatus.FORBIDDEN, ErrorCode.ACCESS_DENIED, "Access denied");
    }

    @ExceptionHandler(AuthenticationException.class)
    public ProblemDetail handleAuth(AuthenticationException ex) {
        return problem(HttpStatus.UNAUTHORIZED, ErrorCode.UNAUTHENTICATED, "Authentication required");
    }

    @ExceptionHandler(com.lms.exam.query.validation.QueryValidationException.class)
    public ProblemDetail handleQueryValidation(com.lms.exam.query.validation.QueryValidationException ex) {
        boolean forbidden = "EXPORT_FORBIDDEN".equals(ex.getCode());
        ProblemDetail pd = problem(
                forbidden ? HttpStatus.FORBIDDEN : HttpStatus.BAD_REQUEST,
                forbidden ? ErrorCode.ACCESS_DENIED : ErrorCode.VALIDATION_FAILED,
                ex.getMessage());
        if (!ex.getFieldErrors().isEmpty()) {
            pd.setProperty("fieldErrors", ex.getFieldErrors());
        }
        return pd;
    }

    // 7. Everything unexpected: log everything, tell the client almost nothing
    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpected(Exception ex) {
        log.error("Unhandled exception", ex);
        return problem(HttpStatus.INTERNAL_SERVER_ERROR, ErrorCode.INTERNAL_ERROR,
                "An unexpected error occurred. Quote the trace ID if you contact support.");
    }

    private ProblemDetail problem(HttpStatus status, ErrorCode code, String detail) {
        ProblemDetail pd = ProblemDetail.forStatusAndDetail(status, detail);
        pd.setProperty("code", code.name());
        pd.setProperty("traceId", MDC.get("requestId"));
        pd.setProperty("timestamp", Instant.now().toString());
        return pd;
    }
}