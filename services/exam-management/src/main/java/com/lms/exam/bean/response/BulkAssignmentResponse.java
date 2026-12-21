package com.lms.exam.bean.response;

import java.util.List;
import java.util.UUID;

public record BulkAssignmentResponse(
        int requestedCount,
        int assignedCount,
        int rejectedCount,
        List<AssignmentResponse> assigned,
        List<Rejection> rejected) {

    public record Rejection(UUID candidateId, String reason) {
    }
}
