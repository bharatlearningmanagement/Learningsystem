package com.lms.exam.bean.response;

import com.lms.exam.domain.AssignmentStatus;
import com.lms.exam.domain.ExamMode;
import com.lms.exam.domain.ExamType;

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
        ExamType type,
        ExamMode mode,
        int durationMinutes,
        BigDecimal passingMarks,
        String instructions,
        AssignmentStatus assignmentStatus,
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
