package com.lms.exam.service.impl;

import com.lms.exam.api.response.CandidateExamResponse;
import com.lms.exam.domain.AssignmentStatus;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.domain.ScheduleStatus;
import com.lms.exam.entity.ExamAssignment;
import com.lms.exam.entity.Examination;
import com.lms.exam.repository.ExamAssignmentRepository;
import com.lms.exam.repository.ExamScheduleRepository;
import com.lms.exam.repository.ExaminationRepository;
import com.lms.exam.service.CandidateExamService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class CandidateExamServiceImpl implements CandidateExamService {
    private final ExamAssignmentRepository assignments;
    private final ExaminationRepository examinations;
    private final ExamScheduleRepository schedules;

    public CandidateExamServiceImpl(
            ExamAssignmentRepository assignments,
            ExaminationRepository examinations,
            ExamScheduleRepository schedules) {
        this.assignments = assignments;
        this.examinations = examinations;
        this.schedules = schedules;
    }

    @Override
    public List<CandidateExamResponse> listAssignedExams(UUID candidateId) {
        return assignments.findByCandidateIdAndStatusOrderByAssignedAtDesc(
                        candidateId, AssignmentStatus.ASSIGNED)
                .stream()
                .flatMap(assignment -> examinations.findById(assignment.getExamId())
                        .filter(exam -> exam.getStatus() == ExamStatus.PUBLISHED)
                        .map(exam -> toResponse(assignment, exam))
                        .stream())
                .toList();
    }

    private CandidateExamResponse toResponse(
            ExamAssignment assignment, Examination exam) {
        List<CandidateExamResponse.Schedule> examSchedules =
                schedules.findByExamIdOrderByStartTimeAsc(exam.getId()).stream()
                        .filter(schedule -> schedule.getStatus() == ScheduleStatus.SCHEDULED)
                        .map(schedule -> new CandidateExamResponse.Schedule(
                                schedule.getStartTime(), schedule.getEndTime(), schedule.getTimeZone(),
                                schedule.isLateEntryAllowed()))
                        .toList();
        return new CandidateExamResponse(
                assignment.getId(),
                exam.getId(),
                exam.getCode(),
                exam.getName(),
                exam.getDescription(),
                exam.getType(),
                exam.getMode(),
                exam.getDurationMinutes(),
                exam.getPassingMarks(),
                exam.getInstructions(),
                assignment.getStatus(),
                assignment.getMaxAttempts(),
                assignment.getAssignedAt(),
                examSchedules);
    }
}
