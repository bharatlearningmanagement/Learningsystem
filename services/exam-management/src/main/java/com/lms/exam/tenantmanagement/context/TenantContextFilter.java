package com.lms.exam.tenantmanagement.context;

import com.lms.exam.application.ApiException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

public class TenantContextFilter extends OncePerRequestFilter {
    public static final String TENANT_HEADER = "X-Tenant-Id";
    public static final String ALT_TENANT_HEADER = "X-University-Id";

    private final TenantContextResolver resolver;

    public TenantContextFilter(TenantContextResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            String path = request.getRequestURI();
            boolean skipHeaderValidation = path != null
                    && (path.endsWith("/tenant/my-universities") || path.endsWith("/tenant/switch"));
            if (authentication instanceof JwtAuthenticationToken jwt && jwt.isAuthenticated()) {
                UUID requestedUniversityId = skipHeaderValidation ? null : extractRequestedUniversityId(request);
                TenantContext context = resolver.resolve(jwt, requestedUniversityId);
                TenantContextHolder.set(context);
            }
            filterChain.doFilter(request, response);
        } catch (ApiException exception) {
            response.setStatus(exception.getStatus().value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(
                    "{\"status\":" + exception.getStatus().value()
                            + ",\"detail\":\"" + escapeJson(exception.getMessage()) + "\"}");
        } finally {
            TenantContextHolder.clear();
        }
    }

    private UUID extractRequestedUniversityId(HttpServletRequest request) {
        String raw = request.getHeader(TENANT_HEADER);
        if (raw == null || raw.isBlank()) {
            raw = request.getHeader(ALT_TENANT_HEADER);
        }
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException exception) {
            throw ApiException.badRequest("Invalid " + TENANT_HEADER + " header: must be a UUID");
        }
    }

    private String escapeJson(String value) {
        if (value == null) return "";
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
