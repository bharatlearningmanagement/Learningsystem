package com.lms.exam.controller;

import com.lms.exam.api.CorrelationIdFilter;
import com.lms.exam.application.ApiException;
import com.lms.exam.query.validation.QueryValidationException;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(ApiException.class)
    ProblemDetail handleApiException(ApiException exception, HttpServletRequest request) {
        return problem(exception.getStatus(), exception.getMessage(), request);
    }

    @ExceptionHandler(QueryValidationException.class)
    ProblemDetail handleQueryValidation(QueryValidationException exception, HttpServletRequest request) {
        HttpStatus status = "EXPORT_FORBIDDEN".equals(exception.getCode()) ? HttpStatus.FORBIDDEN : HttpStatus.BAD_REQUEST;
        ProblemDetail detail = problem(status, exception.getMessage(), request);
        detail.setProperty("code", exception.getCode());
        if (!exception.getFieldErrors().isEmpty()) {
            detail.setProperty("fieldErrors", exception.getFieldErrors());
        }
        return detail;
    }

    @ExceptionHandler(MethodArgumentNotValidException.class)
    ProblemDetail handleValidation(MethodArgumentNotValidException exception, HttpServletRequest request) {
        ProblemDetail detail = problem(HttpStatus.BAD_REQUEST, "Request validation failed", request);
        Map<String, String> errors = new LinkedHashMap<>();
        exception.getBindingResult().getFieldErrors()
                .forEach(error -> errors.putIfAbsent(error.getField(), error.getDefaultMessage()));
        detail.setProperty("errors", errors);
        return detail;
    }

    @ExceptionHandler({DataIntegrityViolationException.class, ObjectOptimisticLockingFailureException.class})
    ProblemDetail handleConflict(Exception exception, HttpServletRequest request) {
        return problem(HttpStatus.CONFLICT, "The request conflicts with current examination data", request);
    }

    private ProblemDetail problem(HttpStatus status, String message, HttpServletRequest request) {
        ProblemDetail detail = ProblemDetail.forStatusAndDetail(status, message);
        detail.setTitle(status.getReasonPhrase());
        detail.setType(URI.create("about:blank"));
        detail.setInstance(URI.create(request.getRequestURI()));
        Object correlationId = request.getAttribute(CorrelationIdFilter.ATTRIBUTE_NAME);
        if (correlationId instanceof UUID id) detail.setProperty("correlationId", id.toString());
        return detail;
    }
}
