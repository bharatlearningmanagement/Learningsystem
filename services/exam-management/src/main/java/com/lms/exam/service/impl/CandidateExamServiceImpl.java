package com.lms.exam.service.impl;

import com.lms.exam.bean.response.CandidateExamResponse;
import com.lms.exam.bean.response.CandidatePaperResponse;
import com.lms.exam.domain.AssignmentStatus;
import com.lms.exam.domain.AttemptStatus;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.domain.PaperSnapshotStatus;
import com.lms.exam.domain.ScheduleStatus;
import com.lms.exam.application.ApiException;
import com.lms.exam.entity.ExamAssignment;
import com.lms.exam.entity.ExamAttempt;
import com.lms.exam.entity.ExamSettings;
import com.lms.exam.entity.ExamPaperItem;
import com.lms.exam.entity.ExamPaperSnapshot;
import com.lms.exam.entity.ExamSection;
import com.lms.exam.entity.Examination;
import com.lms.exam.repository.ExamAssignmentRepository;
import com.lms.exam.repository.ExamAttemptRepository;
import com.lms.exam.repository.ExamSettingsRepository;
import com.lms.exam.repository.ExamPaperItemRepository;
import com.lms.exam.repository.ExamPaperSnapshotRepository;
import com.lms.exam.repository.ExamSectionRepository;
import com.lms.exam.repository.ExamScheduleRepository;
import com.lms.exam.repository.ExaminationRepository;
import com.lms.exam.service.CandidateExamService;
import com.lms.exam.service.CandidateQuestionContentProvider;
import com.lms.exam.service.CandidateQuestionContentSanitizer;
import com.lms.exam.service.CandidatePaperOrder;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Random;
import java.util.UUID;
import java.util.stream.Collectors;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.JsonNodeFactory;

@Service
@Transactional(readOnly = true)
public class CandidateExamServiceImpl implements CandidateExamService {
    private final ExamAssignmentRepository assignments;
    private final ExamAttemptRepository attempts;
    private final ExamSettingsRepository settings;
    private final ExaminationRepository examinations;
    private final ExamScheduleRepository schedules;
    private final ExamPaperSnapshotRepository snapshots;
    private final ExamSectionRepository sections;
    private final ExamPaperItemRepository paperItems;
    private final CandidateQuestionContentProvider questionContent;

    public CandidateExamServiceImpl(
            ExamAssignmentRepository assignments,
            ExamAttemptRepository attempts,
            ExamSettingsRepository settings,
            ExaminationRepository examinations,
            ExamScheduleRepository schedules,
            ExamPaperSnapshotRepository snapshots,
            ExamSectionRepository sections,
            ExamPaperItemRepository paperItems,
            CandidateQuestionContentProvider questionContent) {
        this.assignments = assignments;
        this.attempts = attempts;
        this.settings = settings;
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
        ExamAssignment assignment = assignments.findByExamIdAndCandidateIdAndStatus(
                        examId, candidateId, AssignmentStatus.ASSIGNED)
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
        ExamAttempt attempt = attempts.findFirstByAssignmentIdAndStatusOrderByAttemptNumberDesc(
                        assignment.getId(), AttemptStatus.IN_PROGRESS)
                .filter(value -> now.isBefore(value.getDeadlineAt()))
                .orElseThrow(() -> ApiException.conflict("An active examination attempt is required"));
        ExamSettings examSettings = settings.findByExamId(examId)
                .orElseThrow(() -> ApiException.notFound("Examination settings"));

        UUID snapshotId = attempt.getPaperSnapshotId();
        ExamPaperSnapshot snapshot = snapshotId == null
                ? null
                : snapshots.findByIdAndExamId(snapshotId, examId)
                        .filter(value -> value.getStatus() == PaperSnapshotStatus.PUBLISHED
                                || value.getStatus() == PaperSnapshotStatus.RETIRED)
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
                        .map(section -> toCandidateSection(section, itemsBySection.getOrDefault(
                                section.getId(), List.of()), examSettings, exam.getOrganisationId(), attempt.getId(), accessToken))
                        .toList();
        return new CandidatePaperResponse(examId, snapshotId, snapshot.getVersionNo(), paperSections);
    }

    private CandidatePaperResponse.Section toCandidateSection(
            ExamSection section, List<ExamPaperItem> items, ExamSettings examSettings,
            UUID organisationId, UUID attemptId, String accessToken) {
        List<ExamPaperItem> ordered = CandidatePaperOrder.section(
                items, attemptId, section.getId(), examSettings.isShuffleQuestions());
        List<CandidatePaperResponse.Question> questions = new ArrayList<>(ordered.size());
        for (int i = 0; i < ordered.size(); i++) {
            int sequence = examSettings.isShuffleQuestions() ? i + 1 : ordered.get(i).getQuestionSequence();
            questions.add(toCandidateQuestion(ordered.get(i), sequence, section.isNegativeMarking(),
                    examSettings, organisationId, attemptId, accessToken));
        }
        return new CandidatePaperResponse.Section(section.getId(), section.getName(), section.getDescription(),
                section.getSequence(), section.getDurationMinutes(), section.isNegativeMarking(), questions);
    }

    private CandidatePaperResponse.Question toCandidateQuestion(
            ExamPaperItem item, int sequence, boolean sectionNegativeMarking,
            ExamSettings examSettings, UUID organisationId, UUID attemptId, String accessToken) {
        CandidateQuestionContentProvider.CandidateQuestion content =
                questionContent.fetch(organisationId, item.getQuestionVersionId(), accessToken);
        JsonNode options = CandidateQuestionContentSanitizer.sanitize(content.options());
        if (examSettings.isShuffleOptions() && options != null && options.isArray()) {
            List<JsonNode> ordered = new ArrayList<>();
            options.forEach(ordered::add);
            Collections.shuffle(ordered, new Random(CandidatePaperOrder.seed(attemptId, item.getQuestionVersionId())));
            var shuffled = JsonNodeFactory.instance.arrayNode();
            ordered.forEach(shuffled::add);
            options = shuffled;
        }
        return new CandidatePaperResponse.Question(
                item.getQuestionVersionId(),
                sequence,
                content.questionType(),
                CandidateQuestionContentSanitizer.sanitize(content.content()),
                options,
                item.getMarks(),
                examSettings.isNegativeMarking() && sectionNegativeMarking
                        ? item.getNegativeMarks() : java.math.BigDecimal.ZERO);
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
                settings.findByExamId(exam.getId())
                        .orElseThrow(() -> ApiException.notFound("Examination settings")).isWebcamRequired(),
                assignment.getAssignedAt(),
                examSchedules);
    }
}
