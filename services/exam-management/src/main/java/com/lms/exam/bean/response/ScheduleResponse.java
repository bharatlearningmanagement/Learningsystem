package com.lms.exam.bean.response;

import com.lms.exam.domain.ScheduleStatus;

import java.time.Instant;
import java.util.UUID;

public record ScheduleResponse(
        UUID id,
        UUID examId,
        Instant startTime,
        Instant endTime,
        String timeZone,
        boolean lateEntryAllowed,
        ScheduleStatus status) {
}
