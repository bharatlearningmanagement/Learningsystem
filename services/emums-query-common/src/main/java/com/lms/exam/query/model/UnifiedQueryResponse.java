package com.lms.exam.query.model;

import java.time.Instant;
import java.util.List;

public record UnifiedQueryResponse<T>(
        List<T> content,
        long totalElements,
        int totalPages,
        int page,
        int size,
        List<SortCondition> appliedSort,
        String queryDigest,
        Instant evaluatedAt
) {
    public static <T> UnifiedQueryResponse<T> of(
            List<T> content,
            long totalElements,
            int page,
            int size,
            List<SortCondition> appliedSort,
            String queryDigest,
            Instant evaluatedAt
    ) {
        int safeSize = Math.max(1, size);
        int totalPages = (int) ((totalElements + safeSize - 1) / safeSize);
        return new UnifiedQueryResponse<>(
                content == null ? List.of() : List.copyOf(content),
                totalElements,
                totalPages,
                page,
                size,
                appliedSort == null ? List.of() : List.copyOf(appliedSort),
                queryDigest,
                evaluatedAt
        );
    }
}
