package com.lms.exam.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lms.exam.application.ApiException;
import com.lms.exam.service.ScheduleService;
import com.lms.exam.entity.ExamSchedule;
import com.lms.exam.entity.ExamAuditLog;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.entity.Examination;
import com.lms.exam.domain.ScheduleStatus;
import com.lms.exam.repository.ExamScheduleRepository;
import com.lms.exam.repository.ExamAuditLogRepository;
import com.lms.exam.repository.ExaminationRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.ZoneId;
import java.time.DateTimeException;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class ScheduleServiceImpl implements ScheduleService {
    private final ExamScheduleRepository schedules;
    private final ExaminationRepository examinations;
    private final ExamAuditLogRepository auditLogs;
    private final ObjectMapper objectMapper;

    public ScheduleServiceImpl(
            ExamScheduleRepository schedules, ExaminationRepository examinations,
            ExamAuditLogRepository auditLogs, ObjectMapper objectMapper) {
        this.schedules = schedules;
        this.examinations = examinations;
        this.auditLogs = auditLogs;
        this.objectMapper = objectMapper;
    }

    @Override
    public ExamSchedule create(UUID organisationId, UUID examId, UUID actorId,
                               boolean administrator, ScheduleCommand command) {
        Examination exam = editableExam(organisationId, examId, actorId, administrator);
        validateWindow(command);
        try {
            ExamSchedule saved = schedules.saveAndFlush(ExamSchedule.create(exam.getId(), command.startTime(),
                    command.endTime(), validatedZone(command.timeZone()), command.lateEntryAllowed()));
            auditLogs.save(ExamAuditLog.create(examId, "EXAM_SCHEDULE_CREATED", actorId,
                    null, scheduleValues(saved), null));
            return saved;
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("Schedule overlaps another active schedule for this examination");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public ExamSchedule get(UUID organisationId, UUID examId, UUID scheduleId,
                           UUID actorId, boolean administrator) {
        findExam(organisationId, examId, actorId, administrator);
        return schedules.findByIdAndExamId(scheduleId, examId)
                .orElseThrow(() -> ApiException.notFound("Examination schedule"));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExamSchedule> list(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        findExam(organisationId, examId, actorId, administrator);
        return schedules.findByExamIdOrderByStartTimeAsc(examId);
    }

    @Override
    public ExamSchedule update(UUID organisationId, UUID examId, UUID scheduleId, UUID actorId,
                               boolean administrator, ScheduleCommand command) {
        editableExam(organisationId, examId, actorId, administrator);
        ExamSchedule schedule = schedules.findByIdAndExamId(scheduleId, examId)
                .orElseThrow(() -> ApiException.notFound("Examination schedule"));
        if (schedule.getStatus() != ScheduleStatus.SCHEDULED) {
            throw ApiException.conflict("Only active schedules can be modified");
        }
        if (!schedule.getStartTime().isAfter(Instant.now())) {
            throw ApiException.conflict("A schedule that has started cannot be modified");
        }
        ObjectNode oldValues = scheduleValues(schedule);
        validateWindow(command);
        schedule.update(command.startTime(), command.endTime(), validatedZone(command.timeZone()),
                command.lateEntryAllowed());
        try {
            schedules.flush();
            auditLogs.save(ExamAuditLog.create(examId, "EXAM_SCHEDULE_UPDATED", actorId,
                    oldValues, scheduleValues(schedule), null));
            return schedule;
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("Schedule overlaps another active schedule for this examination");
        }
    }

    @Override
    public ExamSchedule cancel(UUID organisationId, UUID examId, UUID scheduleId,
                               UUID actorId, boolean administrator) {
        editableExam(organisationId, examId, actorId, administrator);
        ExamSchedule schedule = schedules.findByIdAndExamId(scheduleId, examId)
                .orElseThrow(() -> ApiException.notFound("Examination schedule"));
        if (schedule.getStatus() != ScheduleStatus.SCHEDULED) {
            throw ApiException.conflict("Only active schedules can be cancelled");
        }
        if (!schedule.getStartTime().isAfter(Instant.now())) {
            throw ApiException.conflict("A schedule that has started cannot be cancelled");
        }
        ObjectNode oldValues = scheduleValues(schedule);
        schedule.cancel();
        auditLogs.save(ExamAuditLog.create(examId, "EXAM_SCHEDULE_CANCELLED", actorId,
                oldValues, scheduleValues(schedule), null));
        return schedule;
    }

    private void validateWindow(ScheduleCommand command) {
        if (command.startTime() == null || command.endTime() == null
                || !command.startTime().isBefore(command.endTime())) {
            throw ApiException.badRequest("Schedule start time must be earlier than end time");
        }
    }

    private String validatedZone(String zone) {
        try {
            return ZoneId.of(zone).getId();
        } catch (DateTimeException | NullPointerException exception) {
            throw ApiException.badRequest("timeZone must be a valid IANA time-zone identifier");
        }
    }

    private Examination editableExam(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = findExam(organisationId, examId, actorId, administrator);
        if (exam.getStatus() != ExamStatus.DRAFT && exam.getStatus() != ExamStatus.APPROVED) {
            throw ApiException.conflict("Schedules may only be changed for draft or approved examinations");
        }
        return exam;
    }

    private Examination findExam(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
        if (!administrator && !exam.getCreatedBy().equals(actorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorised to access this examination");
        }
        return exam;
    }

    private ObjectNode scheduleValues(ExamSchedule schedule) {
        return objectMapper.createObjectNode()
                .put("scheduleId", schedule.getId().toString())
                .put("startTime", schedule.getStartTime().toString())
                .put("endTime", schedule.getEndTime().toString())
                .put("timeZone", schedule.getTimeZone())
                .put("lateEntryAllowed", schedule.isLateEntryAllowed())
                .put("status", schedule.getStatus().name());
    }
}
