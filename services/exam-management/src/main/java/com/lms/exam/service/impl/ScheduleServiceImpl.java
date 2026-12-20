package com.lms.exam.service.impl;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.ScheduleService;
import com.lms.exam.entity.ExamSchedule;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.entity.Examination;
import com.lms.exam.domain.ScheduleStatus;
import com.lms.exam.repository.ExamScheduleRepository;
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

    public ScheduleServiceImpl(ExamScheduleRepository schedules, ExaminationRepository examinations) {
        this.schedules = schedules;
        this.examinations = examinations;
    }

    @Override
    public ExamSchedule create(UUID organisationId, UUID examId, UUID actorId,
                               boolean administrator, ScheduleCommand command) {
        Examination exam = editableExam(organisationId, examId, actorId, administrator);
        validateWindow(command);
        try {
            return schedules.saveAndFlush(ExamSchedule.create(exam.getId(), command.startTime(),
                    command.endTime(), validatedZone(command.timeZone()), command.lateEntryAllowed()));
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("Schedule overlaps another active schedule for this examination");
        }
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
        validateWindow(command);
        schedule.update(command.startTime(), command.endTime(), validatedZone(command.timeZone()),
                command.lateEntryAllowed());
        try {
            schedules.flush();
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
        schedule.cancel();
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
}
