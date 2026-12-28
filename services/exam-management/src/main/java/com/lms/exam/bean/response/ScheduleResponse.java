package com.lms.exam.bean.response;

import java.time.Instant;
import java.util.UUID;

public record ScheduleResponse(
        UUID id,
        UUID examId,
        Instant startTime,
        Instant endTime,
        String timeZone,
        boolean lateEntryAllowed,
        String status) {
}
