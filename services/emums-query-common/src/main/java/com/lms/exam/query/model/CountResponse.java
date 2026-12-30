package com.lms.exam.query.model;

import java.time.Instant;

public record CountResponse(
        long totalElements,
        String queryDigest,
        Instant evaluatedAt
) {
}
