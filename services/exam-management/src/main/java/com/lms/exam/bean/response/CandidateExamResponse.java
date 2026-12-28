package com.lms.exam.bean.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record CandidateExamResponse(
        UUID assignmentId,
        UUID examId,
        String code,
        String name,
        String description,
        String type,
        String mode,
        int durationMinutes,
        BigDecimal passingMarks,
        String instructions,
        String assignmentStatus,
        int maxAttempts,
        boolean webcamRequired,
        Instant assignedAt,
        List<Schedule> schedules) {

    public record Schedule(
            Instant startTime,
            Instant endTime,
            String timeZone,
            boolean lateEntryAllowed) {
    }
}
