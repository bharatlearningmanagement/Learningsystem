package com.lms.exam.service;

import com.lms.exam.bean.response.AdminAttemptResponse;
import com.lms.exam.bean.response.AdminAttemptReviewResponse;
import com.lms.exam.application.ApiException;
import com.lms.exam.domain.AttemptStatus;
import com.lms.exam.entity.ExamAttempt;
import com.lms.exam.entity.Examination;
import com.lms.exam.repository.ExamAttemptRepository;
import com.lms.exam.repository.ExamPaperItemRepository;
import com.lms.exam.repository.ExamSectionRepository;
import com.lms.exam.repository.ExaminationRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional(readOnly = true)
public class ExamAttemptReviewService {
    private final ExaminationRepository examinations;
    private final ExamAttemptRepository attempts;
    private final ExamPaperItemRepository items;
    private final ExamSectionRepository sections;
    private final CandidateQuestionContentProvider content;

    public ExamAttemptReviewService(ExaminationRepository examinations, ExamAttemptRepository attempts,
            ExamPaperItemRepository items, ExamSectionRepository sections, CandidateQuestionContentProvider content) {
        this.examinations = examinations;
        this.attempts = attempts;
        this.items = items;
        this.sections = sections;
        this.content = content;
    }

    public Page<AdminAttemptResponse> list(UUID organisationId, UUID examId, Pageable pageable) {
        Examination exam = exam(organisationId, examId);
        return attempts.findByExamIdAndStatus(examId, AttemptStatus.SUBMITTED, pageable)
                .map(attempt -> summary(attempt, exam));
    }

    public AdminAttemptReviewResponse review(
            UUID organisationId, UUID examId, UUID attemptId, String accessToken) {
        Examination exam = exam(organisationId, examId);
        ExamAttempt attempt = attempts.findByIdAndExamIdAndStatus(attemptId, examId, AttemptStatus.SUBMITTED)
                .orElseThrow(() -> ApiException.notFound("Submitted attempt"));
        var itemsBySection = items.findBySnapshotIdOrderBySectionIdAscQuestionSequenceAsc(attempt.getPaperSnapshotId())
                .stream().collect(java.util.stream.Collectors.groupingBy(item -> item.getSectionId()));
        var questions = sections.findByExamIdOrderBySequenceAsc(examId).stream()
                .flatMap(section -> itemsBySection.getOrDefault(section.getId(), java.util.List.of()).stream()
                .map(item -> {
                    var question = content.fetch(organisationId, item.getQuestionVersionId(), accessToken);
                    return new AdminAttemptReviewResponse.Question(item.getSectionId(), section.getName(), item.getQuestionVersionId(),
                            item.getQuestionSequence(), item.getMarks(), question.questionType(),
                            CandidateQuestionContentSanitizer.sanitize(question.content()),
                            CandidateQuestionContentSanitizer.sanitize(question.options()),
                            attempt.getAnswers().get(item.getQuestionVersionId().toString()));
                })).toList();
        return new AdminAttemptReviewResponse(summary(attempt, exam), questions);
    }

    private Examination exam(UUID organisationId, UUID examId) {
        return examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
    }

    private AdminAttemptResponse summary(ExamAttempt attempt, Examination exam) {
        return new AdminAttemptResponse(attempt.getId(), attempt.getCandidateId(), attempt.getPaperSnapshotId(),
                attempt.getAttemptNumber(), attempt.getGradingStatus(), attempt.getScore(), attempt.getMaximumScore(),
                ExamResultPolicy.outcome(attempt, exam), attempt.getSubmittedAt());
    }
}
