package com.lms.exam.service;

import com.lms.exam.entity.ExamSchedule;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface ScheduleService {
    ExamSchedule create(UUID organisationId, UUID examId, UUID actorId, boolean administrator, ScheduleCommand command);
    ExamSchedule get(UUID organisationId, UUID examId, UUID scheduleId, UUID actorId, boolean administrator);
    List<ExamSchedule> list(UUID organisationId, UUID examId, UUID actorId, boolean administrator);
    ExamSchedule update(UUID organisationId, UUID examId, UUID scheduleId, UUID actorId,
                        boolean administrator, ScheduleCommand command);
    ExamSchedule cancel(UUID organisationId, UUID examId, UUID scheduleId, UUID actorId, boolean administrator);

    record ScheduleCommand(Instant startTime, Instant endTime, String timeZone, boolean lateEntryAllowed) {}
}
