package com.sourcecode.exam.auth_service.security;


import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.Instant;

@Component
public class RestSecurityHandlers implements AuthenticationEntryPoint, AccessDeniedHandler {

    @Override   // 401
    public void commence(HttpServletRequest req, HttpServletResponse res,
                         AuthenticationException ex) throws IOException {
        write(res, HttpStatus.UNAUTHORIZED, "UNAUTHENTICATED", "Authentication required");
    }

    @Override   // 403
    public void handle(HttpServletRequest req, HttpServletResponse res,
                       AccessDeniedException ex) throws IOException {
        write(res, HttpStatus.FORBIDDEN, "ACCESS_DENIED", "Access denied");
    }

    private void write(HttpServletResponse res, HttpStatus status,
                       String code, String detail) throws IOException {
        String traceId = MDC.get("requestId");
        String json = """
                {"title":"%s","status":%d,"detail":"%s","code":"%s","traceId":%s,"timestamp":"%s"}
                """.formatted(
                status.getReasonPhrase(),
                status.value(),
                detail,
                code,
                traceId == null ? "null" : "\"" + traceId + "\"",
                Instant.now());

        res.setStatus(status.value());
        res.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        res.setCharacterEncoding(StandardCharsets.UTF_8.name());
        res.getWriter().write(json);
    }
}