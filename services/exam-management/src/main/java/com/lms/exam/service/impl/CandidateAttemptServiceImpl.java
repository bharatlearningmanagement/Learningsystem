package com.lms.exam.service.impl;

import com.lms.exam.api.response.CandidateAttemptResponse;
import com.lms.exam.api.response.ProctorEventResponse;
import com.lms.exam.application.ApiException;
import com.lms.exam.domain.AssignmentStatus;
import com.lms.exam.domain.AttemptStatus;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.domain.GradingStatus;
import com.lms.exam.domain.ProctorEventType;
import com.lms.exam.domain.ResultVisibility;
import com.lms.exam.domain.ScheduleStatus;
import com.lms.exam.entity.ExamAssignment;
import com.lms.exam.entity.ExamAttempt;
import com.lms.exam.entity.ExamPaperItem;
import com.lms.exam.entity.ExamPaperSnapshot;
import com.lms.exam.entity.ExamProctorEvent;
import com.lms.exam.entity.ExamSchedule;
import com.lms.exam.entity.ExamSettings;
import com.lms.exam.entity.Examination;
import com.lms.exam.repository.ExamAssignmentRepository;
import com.lms.exam.repository.ExamAttemptRepository;
import com.lms.exam.repository.ExamPaperItemRepository;
import com.lms.exam.repository.ExamPaperSnapshotRepository;
import com.lms.exam.repository.ExamProctorEventRepository;
import com.lms.exam.repository.ExamScheduleRepository;
import com.lms.exam.repository.ExamSettingsRepository;
import com.lms.exam.repository.ExaminationRepository;
import com.lms.exam.service.CandidateAttemptService;
import com.lms.exam.service.QuestionGrader;
import org.springframework.http.HttpStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@Transactional
public class CandidateAttemptServiceImpl implements CandidateAttemptService {
    private static final Set<String> PROCTOR_METADATA_FIELDS =
            Set.of("visibilityState", "tabChangeCount", "reasonCode", "deviceState");

    private final ExamAssignmentRepository assignments;
    private final ExamAttemptRepository attempts;
    private final ExamPaperItemRepository paperItems;
    private final ExamPaperSnapshotRepository snapshots;
    private final ExamProctorEventRepository proctorEvents;
    private final ExamScheduleRepository schedules;
    private final ExamSettingsRepository settings;
    private final ExaminationRepository examinations;
    private final QuestionGrader grader;

    public CandidateAttemptServiceImpl(
            ExamAssignmentRepository assignments,
            ExamAttemptRepository attempts,
            ExamPaperItemRepository paperItems,
            ExamPaperSnapshotRepository snapshots,
            ExamProctorEventRepository proctorEvents,
            ExamScheduleRepository schedules,
            ExamSettingsRepository settings,
            ExaminationRepository examinations,
            QuestionGrader grader) {
        this.assignments = assignments;
        this.attempts = attempts;
        this.paperItems = paperItems;
        this.snapshots = snapshots;
        this.proctorEvents = proctorEvents;
        this.schedules = schedules;
        this.settings = settings;
        this.examinations = examinations;
        this.grader = grader;
    }

    @Override
    public CandidateAttemptResponse start(UUID candidateId, UUID examId, String accessToken) {
        ExamAssignment assignment = assignments.findLockedActiveAssignment(
                        examId, candidateId, AssignmentStatus.ASSIGNED)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Assigned examination not found"));
        Examination exam = examinations.findById(examId)
                .filter(value -> value.getStatus() == ExamStatus.PUBLISHED)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Assigned examination not found"));
        ExamSettings examSettings = getSettings(examId);
        int attemptLimit = Math.min(assignment.getMaxAttempts(), examSettings.getMaxAttempts());

        ExamAttempt activeAttempt = attempts.findFirstByAssignmentIdAndStatusOrderByAttemptNumberDesc(
                assignment.getId(), AttemptStatus.IN_PROGRESS).orElse(null);
        Instant now = Instant.now();
        if (activeAttempt != null && !now.isBefore(activeAttempt.getDeadlineAt())) {
            activeAttempt.expire();
            attempts.flush();
            activeAttempt = null;
        }
        if (activeAttempt != null) {
            ExamSchedule schedule = activeSchedule(examId);
            return switch (examSettings.getSessionRecoveryPolicy()) {
                case RESUME -> response(activeAttempt, examSettings, exam);
                case RESTART -> {
                    if (attempts.countByAssignmentId(assignment.getId()) >= attemptLimit) {
                        throw ApiException.conflict("The maximum number of examination attempts has been reached");
                    }
                    activeAttempt.expire();
                    attempts.flush();
                    yield createAttempt(assignment, exam, examSettings, schedule, now);
                }
                case DENY -> throw ApiException.conflict("An examination attempt is already in progress");
            };
        }
        long previousAttempts = attempts.countByAssignmentId(assignment.getId());
        if (previousAttempts >= attemptLimit) {
            ExamAttempt latest = attempts.findFirstByAssignmentIdOrderByAttemptNumberDesc(assignment.getId())
                    .orElseThrow(() -> ApiException.conflict(
                            "The maximum number of examination attempts has been reached"));
            if (latest.getStatus() == AttemptStatus.SUBMITTED) {
                return response(latest, examSettings, exam);
            }
            throw ApiException.conflict("The maximum number of examination attempts has been reached");
        }
        ExamSchedule schedule = activeSchedule(examId);
        return createAttempt(assignment, exam, examSettings, schedule, now);
    }

    @Override
    public CandidateAttemptResponse saveAnswer(
            UUID candidateId, UUID attemptId, UUID questionVersionId, String answer) {
        ExamAttempt attempt = findLockedAttempt(candidateId, attemptId);
        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS) {
            throw ApiException.conflict("Answers can only be saved to an in-progress attempt");
        }
        if (!Instant.now().isBefore(attempt.getDeadlineAt())) {
            attempt.expire();
            return response(attempt, getSettings(attempt.getExamId()), findExam(attempt.getExamId()));
        }
        UUID snapshotId = findExam(attempt.getExamId()).getPublishedPaperSnapshotId();
        if (snapshotId == null || !paperItems.existsBySnapshotIdAndQuestionVersionId(
                snapshotId, questionVersionId)) {
            throw ApiException.badRequest("Question does not belong to this published examination");
        }
        if (answer == null || answer.isBlank() || answer.length() > 10_000) {
            throw ApiException.badRequest("Answer must be non-empty and no larger than 10 KB");
        }
        attempt.saveAnswer(questionVersionId, answer);
        return response(attempt, getSettings(attempt.getExamId()), findExam(attempt.getExamId()));
    }

    @Override
    public CandidateAttemptResponse submit(UUID candidateId, UUID attemptId, String accessToken) {
        ExamAttempt attempt = findLockedAttempt(candidateId, attemptId);
        return submitAttempt(attempt, candidateId, accessToken, false);
    }

    @Override
    public boolean autoSubmitExpired(UUID attemptId, String serviceToken) {
        ExamAttempt attempt = attempts.findLockedById(attemptId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Examination attempt not found"));
        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS
                || Instant.now().isBefore(attempt.getDeadlineAt())) {
            return false;
        }
        submitAttempt(attempt, attempt.getCandidateId(), serviceToken, true);
        return true;
    }

    private CandidateAttemptResponse submitAttempt(
            ExamAttempt attempt, UUID candidateId, String accessToken, boolean automatic) {
        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS) {
            throw ApiException.conflict("Only an in-progress attempt can be submitted");
        }
        Instant submittedAt = automatic ? attempt.getDeadlineAt() : Instant.now();
        if (!automatic && !submittedAt.isBefore(attempt.getDeadlineAt())) {
            attempt.expire();
            return response(attempt, getSettings(attempt.getExamId()), findExam(attempt.getExamId()));
        }

        Examination exam = findExam(attempt.getExamId());
        List<ExamPaperItem> items = paperItems.findBySnapshotIdOrderBySectionIdAscQuestionSequenceAsc(
                exam.getPublishedPaperSnapshotId());
        Map<UUID, ExamPaperItem> itemByQuestion = items.stream()
                .collect(Collectors.toMap(ExamPaperItem::getQuestionVersionId, item -> item));
        List<QuestionGrader.Answer> answers = new java.util.ArrayList<>();
        attempt.getAnswers().forEach((questionIdText, answer) -> {
            UUID questionId;
            try {
                questionId = UUID.fromString(questionIdText);
            } catch (IllegalArgumentException exception) {
                throw new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "Stored attempt contains an invalid question id");
            }
            ExamPaperItem item = itemByQuestion.get(questionId);
            if (item == null) {
                throw new ApiException(HttpStatus.CONFLICT, "Attempt contains a question outside its published paper");
            }
            answers.add(new QuestionGrader.Answer(
                    questionId, answer, item.getMarks(), item.getNegativeMarks()));
        });

        Map<UUID, BigDecimal> grades = answers.isEmpty()
                ? Map.of()
                : validateGrades(attempt, answers, grader.grade(
                        attempt.getExamId(), candidateId, attempt.getId(), answers, accessToken));
        BigDecimal score = grades.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add)
                .max(BigDecimal.ZERO).min(attempt.getMaximumScore());
        attempt.submit(submittedAt);
        attempt.completeGrading(score);
        return response(attempt, getSettings(attempt.getExamId()), exam);
    }

    @Override
    public CandidateAttemptResponse get(UUID candidateId, UUID attemptId) {
        ExamAttempt attempt = attempts.findByIdAndCandidateId(attemptId, candidateId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Examination attempt not found"));
        if (attempt.getStatus() == AttemptStatus.IN_PROGRESS
                && !Instant.now().isBefore(attempt.getDeadlineAt())) {
            attempt.expire();
        }
        return response(attempt, getSettings(attempt.getExamId()), findExam(attempt.getExamId()));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<CandidateAttemptResponse> list(UUID candidateId, Pageable pageable) {
        return attempts.findByCandidateIdOrderByStartedAtDesc(candidateId, pageable)
                .map(attempt -> response(
                        attempt, getSettings(attempt.getExamId()), findExam(attempt.getExamId())));
    }

    @Override
    public ProctorEventResponse recordProctorEvent(
            UUID candidateId, UUID attemptId, ProctorEventType eventType, Instant occurredAt, JsonNode metadata) {
        ExamAttempt attempt = findLockedAttempt(candidateId, attemptId);
        Instant now = Instant.now();
        if (attempt.getStatus() != AttemptStatus.IN_PROGRESS
                || now.isAfter(attempt.getDeadlineAt())
                || occurredAt.isBefore(attempt.getStartedAt().minusSeconds(60))
                || occurredAt.isAfter(now.plusSeconds(120))) {
            throw ApiException.conflict("Proctor events are accepted only during the active attempt");
        }
        ExamSettings examSettings = getSettings(attempt.getExamId());
        boolean enabled = switch (eventType) {
            case TAB_CHANGED, FOCUS_LOST -> examSettings.isTabChangeMonitoring();
            case WEBCAM_UNAVAILABLE -> examSettings.isWebcamRequired();
            case SCREEN_SHARE_STOPPED -> examSettings.isScreenSharingRequired();
        };
        if (!enabled) throw ApiException.conflict("This proctoring event is not enabled for the examination");
        validateMetadata(metadata);
        ExamProctorEvent saved = proctorEvents.saveAndFlush(
                ExamProctorEvent.create(attemptId, eventType, occurredAt, metadata));
        return new ProctorEventResponse(
                saved.getId(), saved.getAttemptId(), candidateId, saved.getEventType(),
                saved.getOccurredAt(), saved.getReceivedAt(), saved.getMetadata());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProctorEventResponse> reviewProctorEvents(
            UUID organisationId, UUID examId, Pageable pageable) {
        examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Examination not found"));
        return proctorEvents.findByExamId(examId, pageable);
    }

    private CandidateAttemptResponse createAttempt(
            ExamAssignment assignment, Examination exam, ExamSettings examSettings,
            ExamSchedule schedule, Instant now) {
        ExamPaperSnapshot snapshot = snapshots.findByIdAndExamIdAndStatus(
                        exam.getPublishedPaperSnapshotId(), exam.getId(),
                        com.lms.exam.domain.PaperSnapshotStatus.PUBLISHED)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Published question paper not found"));
        BigDecimal maximumScore = paperItems.totalMarks(snapshot.getId());
        Instant deadline = now.plus(Duration.ofMinutes(exam.getDurationMinutes()));
        if (schedule.getEndTime().isBefore(deadline)) deadline = schedule.getEndTime();
        int attemptNumber = Math.toIntExact(attempts.countByAssignmentId(assignment.getId()) + 1);
        ExamAttempt attempt = attempts.saveAndFlush(ExamAttempt.start(
                assignment.getId(), exam.getId(), assignment.getCandidateId(), attemptNumber,
                maximumScore, now, deadline));
        return response(attempt, examSettings, exam);
    }

    private Map<UUID, BigDecimal> validateGrades(
            ExamAttempt attempt, List<QuestionGrader.Answer> answers, List<QuestionGrader.GradeResult> results) {
        if (results == null || results.size() != answers.size()) {
            throw new ApiException(HttpStatus.BAD_GATEWAY, "Question Bank returned an incomplete grading response");
        }
        Map<UUID, QuestionGrader.Answer> requested = new HashMap<>();
        answers.forEach(answer -> requested.put(answer.questionVersionId(), answer));
        Map<UUID, BigDecimal> grades = new HashMap<>();
        for (QuestionGrader.GradeResult result : results) {
            QuestionGrader.Answer question = requested.get(result.questionVersionId());
            if (question == null || result.awardedMarks() == null
                    || result.awardedMarks().compareTo(question.marks()) > 0
                    || result.awardedMarks().compareTo(question.negativeMarks().negate()) < 0
                    || grades.putIfAbsent(result.questionVersionId(), result.awardedMarks()) != null) {
                throw new ApiException(HttpStatus.BAD_GATEWAY, "Question Bank returned invalid grading data");
            }
        }
        return grades;
    }

    private ExamAttempt findLockedAttempt(UUID candidateId, UUID attemptId) {
        return attempts.findLockedByIdAndCandidateId(attemptId, candidateId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Examination attempt not found"));
    }

    private ExamSchedule activeSchedule(UUID examId) {
        Instant now = Instant.now();
        return schedules.findByExamIdOrderByStartTimeAsc(examId).stream()
                .filter(schedule -> schedule.getStatus() == ScheduleStatus.SCHEDULED
                        && !now.isBefore(schedule.getStartTime()) && now.isBefore(schedule.getEndTime()))
                .findFirst()
                .orElseThrow(() -> ApiException.conflict("The examination is not currently scheduled"));
    }

    private ExamSettings getSettings(UUID examId) {
        return settings.findByExamId(examId)
                .orElseThrow(() -> ApiException.notFound("Examination settings"));
    }

    private Examination findExam(UUID examId) {
        return examinations.findById(examId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
    }

    private CandidateAttemptResponse response(ExamAttempt attempt, ExamSettings examSettings, Examination exam) {
        boolean visible = attempt.getGradingStatus() == GradingStatus.COMPLETE
                && (examSettings.getResultVisibility() == ResultVisibility.AFTER_SUBMISSION
                    || examSettings.getResultVisibility() == ResultVisibility.AFTER_PUBLICATION
                        && exam.getResultsPublishedAt() != null);
        return new CandidateAttemptResponse(
                attempt.getId(), attempt.getExamId(), attempt.getAttemptNumber(), attempt.getStatus(),
                attempt.getGradingStatus(), attempt.getAnswers(), visible ? attempt.getScore() : null,
                attempt.getMaximumScore(),
                attempt.getStartedAt(), attempt.getDeadlineAt(), attempt.getSubmittedAt());
    }

    private void validateMetadata(JsonNode metadata) {
        if (metadata == null || !metadata.isObject() || metadata.toString().length() > 2_048) {
            throw ApiException.badRequest("Proctor event metadata must be a small JSON object");
        }
        metadata.properties().forEach(entry -> {
            if (!PROCTOR_METADATA_FIELDS.contains(entry.getKey()) || !entry.getValue().isValueNode()) {
                throw ApiException.badRequest("Proctor event metadata contains an unsupported field");
            }
        });
    }
}
