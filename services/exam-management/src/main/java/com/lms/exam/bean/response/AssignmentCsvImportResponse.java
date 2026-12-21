package com.lms.exam.bean.response;

import java.util.List;

public record AssignmentCsvImportResponse(
        int rowsRead, int assignedCount, List<AssignmentResponse> assigned, List<RowError> errors) {
    public record RowError(int row, String candidateId, String reason) {
    }
}
