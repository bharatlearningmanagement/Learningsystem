package com.lms.exam.util;

import com.lms.exam.api.mapper.AssignmentMapper;
import com.lms.exam.bean.response.BulkAssignmentResponse;
import com.lms.exam.service.AssignmentService;

/**
 * Shared response-mapping helpers for examination assignment endpoints.
 */
public final class AssignmentResponseUtils {

    private AssignmentResponseUtils() {
    }

    public static BulkAssignmentResponse toBulkResponse(
            int requestedCount,
            AssignmentService.BulkAssignmentResult result,
            AssignmentMapper mapper) {
        return new BulkAssignmentResponse(
                requestedCount,
                result.assigned().size(),
                result.rejected().size(),
                result.assigned().stream().map(mapper::toResponse).toList(),
                result.rejected().stream()
                        .map(rejection -> new BulkAssignmentResponse.Rejection(
                                rejection.candidateId(), rejection.reason()))
                        .toList());
    }
}
