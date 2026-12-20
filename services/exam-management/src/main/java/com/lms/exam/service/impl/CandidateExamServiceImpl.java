package com.lms.exam.service.impl;

import com.lms.exam.api.response.CandidateExamResponse;
import com.lms.exam.api.response.CandidatePaperResponse;
import com.lms.exam.domain.AssignmentStatus;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.domain.PaperSnapshotStatus;
import com.lms.exam.domain.ScheduleStatus;
import com.lms.exam.application.ApiException;
import com.lms.exam.entity.ExamAssignment;
import com.lms.exam.entity.ExamPaperItem;
import com.lms.exam.entity.ExamPaperSnapshot;
import com.lms.exam.entity.ExamSection;
import com.lms.exam.entity.Examination;
import com.lms.exam.repository.ExamAssignmentRepository;
import com.lms.exam.repository.ExamPaperItemRepository;
import com.lms.exam.repository.ExamPaperSnapshotRepository;
import com.lms.exam.repository.ExamSectionRepository;
import com.lms.exam.repository.ExamScheduleRepository;
import com.lms.exam.repository.ExaminationRepository;
import com.lms.exam.service.CandidateExamService;
import com.lms.exam.service.CandidateQuestionContentProvider;
import com.lms.exam.service.CandidateQuestionContentSanitizer;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class CandidateExamServiceImpl implements CandidateExamService {
    private final ExamAssignmentRepository assignments;
    private final ExaminationRepository examinations;
    private final ExamScheduleRepository schedules;
    private final ExamPaperSnapshotRepository snapshots;
    private final ExamSectionRepository sections;
    private final ExamPaperItemRepository paperItems;
    private final CandidateQuestionContentProvider questionContent;

    public CandidateExamServiceImpl(
            ExamAssignmentRepository assignments,
            ExaminationRepository examinations,
            ExamScheduleRepository schedules,
            ExamPaperSnapshotRepository snapshots,
            ExamSectionRepository sections,
            ExamPaperItemRepository paperItems,
            CandidateQuestionContentProvider questionContent) {
        this.assignments = assignments;
        this.examinations = examinations;
        this.schedules = schedules;
        this.snapshots = snapshots;
        this.sections = sections;
        this.paperItems = paperItems;
        this.questionContent = questionContent;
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

    @Override
    public CandidatePaperResponse getAssignedPaper(UUID candidateId, UUID examId, String accessToken) {
        assignments.findByExamIdAndCandidateIdAndStatus(examId, candidateId, AssignmentStatus.ASSIGNED)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Assigned examination not found"));
        Examination exam = examinations.findById(examId)
                .filter(item -> item.getStatus() == ExamStatus.PUBLISHED)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Assigned examination not found"));

        Instant now = Instant.now();
        boolean scheduledNow = schedules.findByExamIdOrderByStartTimeAsc(examId).stream()
                .anyMatch(schedule -> schedule.getStatus() == ScheduleStatus.SCHEDULED
                        && !now.isBefore(schedule.getStartTime()) && now.isBefore(schedule.getEndTime()));
        if (!scheduledNow) {
            throw ApiException.conflict("The question paper is available only during a scheduled examination");
        }

        UUID snapshotId = exam.getPublishedPaperSnapshotId();
        ExamPaperSnapshot snapshot = snapshotId == null
                ? null
                : snapshots.findByIdAndExamIdAndStatus(snapshotId, examId, PaperSnapshotStatus.PUBLISHED)
                        .orElse(null);
        if (snapshot == null) {
            throw new ApiException(HttpStatus.NOT_FOUND, "Published question paper not found");
        }

        List<ExamPaperItem> assignedItems =
                paperItems.findBySnapshotIdOrderBySectionIdAscQuestionSequenceAsc(snapshotId);
        Map<UUID, List<ExamPaperItem>> itemsBySection = assignedItems.stream()
                .collect(Collectors.groupingBy(ExamPaperItem::getSectionId));
        List<CandidatePaperResponse.Section> paperSections =
                sections.findByExamIdOrderBySequenceAsc(examId).stream()
                        .map(section -> new CandidatePaperResponse.Section(
                                section.getId(),
                                section.getName(),
                                section.getDescription(),
                                section.getSequence(),
                                section.getDurationMinutes(),
                                section.isNegativeMarking(),
                                itemsBySection.getOrDefault(section.getId(), List.of()).stream()
                                        .map(item -> toCandidateQuestion(item, accessToken))
                                        .toList()))
                        .toList();
        return new CandidatePaperResponse(examId, snapshotId, snapshot.getVersionNo(), paperSections);
    }

    private CandidatePaperResponse.Question toCandidateQuestion(ExamPaperItem item, String accessToken) {
        CandidateQuestionContentProvider.CandidateQuestion content =
                questionContent.fetch(item.getQuestionVersionId(), accessToken);
        return new CandidatePaperResponse.Question(
                item.getQuestionVersionId(),
                item.getQuestionSequence(),
                content.questionType(),
                CandidateQuestionContentSanitizer.sanitize(content.content()),
                CandidateQuestionContentSanitizer.sanitize(content.options()),
                item.getMarks(),
                item.getNegativeMarks());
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
