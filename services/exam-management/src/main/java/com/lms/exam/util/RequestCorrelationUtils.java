package com.lms.exam.util;

import com.lms.exam.api.CorrelationIdFilter;
import jakarta.servlet.http.HttpServletRequest;

import java.util.UUID;

/**
 * Shared HTTP request correlation ID lookup helpers.
 */
public final class RequestCorrelationUtils {

    private RequestCorrelationUtils() {
    }

    public static UUID correlationId(HttpServletRequest request) {
        UUID id = correlationIdOrNull(request);
        return id != null ? id : UUID.randomUUID();
    }

    public static UUID correlationIdOrNull(HttpServletRequest request) {
        if (request == null) {
            return null;
        }
        Object attr = request.getAttribute(CorrelationIdFilter.ATTRIBUTE_NAME);
        return attr instanceof UUID id ? id : null;
    }
}
