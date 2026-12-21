package com.lms.exam.service.impl;

import com.lms.exam.application.ApiException;
import com.lms.exam.domain.AttemptStatus;
import com.lms.exam.domain.GradingStatus;
import com.lms.exam.domain.LateEntryPolicy;
import com.lms.exam.domain.ResultVisibility;
import com.lms.exam.domain.SessionRecoveryPolicy;
import com.lms.exam.entity.ExamAttempt;
import com.lms.exam.entity.ExamPaperItem;
import com.lms.exam.entity.ExamSettings;
import com.lms.exam.entity.ExamSection;
import com.lms.exam.entity.Examination;
import com.lms.exam.repository.ExamAssignmentRepository;
import com.lms.exam.repository.ExamAttemptRepository;
import com.lms.exam.repository.ExamPaperItemRepository;
import com.lms.exam.repository.ExamPaperSnapshotRepository;
import com.lms.exam.repository.ExamProctorEventRepository;
import com.lms.exam.repository.ExamScheduleRepository;
import com.lms.exam.repository.ExamSettingsRepository;
import com.lms.exam.repository.ExamSectionRepository;
import com.lms.exam.repository.ExaminationRepository;
import com.lms.exam.service.LateEntryPolicyValidator;
import com.lms.exam.service.QuestionGrader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CandidateAttemptAutoSubmitTest {
    private final ExamAttemptRepository attempts = mock(ExamAttemptRepository.class);
    private final ExamSettingsRepository settings = mock(ExamSettingsRepository.class);
    private final ExaminationRepository examinations = mock(ExaminationRepository.class);
    private final ExamPaperItemRepository items = mock(ExamPaperItemRepository.class);
    private final ExamSectionRepository sections = mock(ExamSectionRepository.class);
    private final QuestionGrader grader = mock(QuestionGrader.class);
    private final CandidateAttemptServiceImpl service = new CandidateAttemptServiceImpl(
            mock(ExamAssignmentRepository.class), attempts, items, mock(ExamPaperSnapshotRepository.class),
            mock(ExamProctorEventRepository.class), mock(ExamScheduleRepository.class), settings,
            sections, examinations, grader, new LateEntryPolicyValidator(5));

    @Test
    void expiredAutoSubmitIsPendingBeforeGradingAndCanBeRetried() {
        UUID examId = UUID.randomUUID();
        UUID questionId = UUID.randomUUID();
        UUID snapshotId = UUID.randomUUID();
        Instant deadline = Instant.now().minusSeconds(1);
        ExamAttempt attempt = ExamAttempt.start(UUID.randomUUID(), examId, snapshotId, UUID.randomUUID(), 1,
                BigDecimal.TEN, deadline.minusSeconds(60), deadline);
        attempt.saveAnswer(questionId, "answer");
        when(attempts.findLockedById(attempt.getId())).thenReturn(Optional.of(attempt));
        when(settings.findByExamId(examId)).thenReturn(Optional.of(settings(true)));

        assertThat(service.finalizeExpired(attempt.getId())).isTrue();
        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.SUBMITTED);
        assertThat(attempt.getGradingStatus()).isEqualTo(GradingStatus.PENDING);
        assertThat(attempt.getSubmittedAt()).isEqualTo(deadline);

        Examination exam = mock(Examination.class);
        ExamPaperItem item = mock(ExamPaperItem.class);
        when(examinations.findById(examId)).thenReturn(Optional.of(exam));
        when(exam.getPublishedPaperSnapshotId()).thenReturn(snapshotId);
        when(items.findBySnapshotIdOrderBySectionIdAscQuestionSequenceAsc(snapshotId)).thenReturn(List.of(item));
        when(item.getQuestionVersionId()).thenReturn(questionId);
        when(item.getMarks()).thenReturn(BigDecimal.TEN);
        when(item.getNegativeMarks()).thenReturn(BigDecimal.ZERO);
        when(grader.grade(any(), any(), any(), any(), any()))
                .thenThrow(ApiException.conflict("Question Bank unavailable"))
                .thenReturn(List.of(new QuestionGrader.GradeResult(questionId, BigDecimal.TEN)));
        assertThatThrownBy(() -> service.gradePending(attempt.getId(), "service-token"))
                .isInstanceOf(ApiException.class);
        assertThat(attempt.getGradingStatus()).isEqualTo(GradingStatus.PENDING);
        assertThat(attempt.getAnswers()).containsEntry(questionId.toString(), "answer");
        assertThat(service.gradePending(attempt.getId(), "service-token")).isTrue();
        assertThat(attempt.getGradingStatus()).isEqualTo(GradingStatus.COMPLETE);
        assertThat(attempt.getScore()).isEqualByComparingTo(BigDecimal.TEN);
    }

    @Test
    void expiredAttemptWithoutAutoSubmitIsNotSubmitted() {
        UUID examId = UUID.randomUUID();
        Instant deadline = Instant.now().minusSeconds(1);
        ExamAttempt attempt = ExamAttempt.start(UUID.randomUUID(), examId, UUID.randomUUID(), UUID.randomUUID(), 1,
                BigDecimal.TEN, deadline.minusSeconds(60), deadline);
        when(attempts.findLockedById(attempt.getId())).thenReturn(Optional.of(attempt));
        when(settings.findByExamId(examId)).thenReturn(Optional.of(settings(false)));

        assertThat(service.finalizeExpired(attempt.getId())).isTrue();
        assertThat(attempt.getStatus()).isEqualTo(AttemptStatus.EXPIRED);
        assertThat(attempt.getSubmittedAt()).isNull();
    }

    @ParameterizedTest
    @CsvSource({"false,false,0", "false,true,0", "true,false,0", "true,true,2"})
    void gradingUsesNegativeMarksOnlyWhenExamAndSectionEnableThem(
            boolean examNegative, boolean sectionNegative, int expectedPenalty) {
        UUID examId = UUID.randomUUID();
        UUID questionId = UUID.randomUUID();
        UUID sectionId = UUID.randomUUID();
        UUID snapshotId = UUID.randomUUID();
        Instant deadline = Instant.now().minusSeconds(1);
        ExamAttempt attempt = ExamAttempt.start(UUID.randomUUID(), examId, snapshotId, UUID.randomUUID(), 1,
                BigDecimal.TEN, deadline.minusSeconds(60), deadline);
        attempt.saveAnswer(questionId, "answer");
        attempt.submit(deadline);
        when(attempts.findLockedById(attempt.getId())).thenReturn(Optional.of(attempt));
        ExamSettings examSettings = ExamSettings.defaults(examId);
        examSettings.update(false, false, examNegative, true, true, true, 1, false, false, false,
                ResultVisibility.AFTER_PUBLICATION, LateEntryPolicy.DENY, 0, SessionRecoveryPolicy.RESUME);
        when(settings.findByExamId(examId)).thenReturn(Optional.of(examSettings));
        Examination exam = mock(Examination.class);
        ExamSection section = mock(ExamSection.class);
        ExamPaperItem item = mock(ExamPaperItem.class);
        when(examinations.findById(examId)).thenReturn(Optional.of(exam));
        when(exam.getId()).thenReturn(examId);
        when(exam.getPublishedPaperSnapshotId()).thenReturn(snapshotId);
        when(sections.findByExamIdOrderBySequenceAsc(examId)).thenReturn(List.of(section));
        when(section.isNegativeMarking()).thenReturn(sectionNegative);
        if (sectionNegative) when(section.getId()).thenReturn(sectionId);
        when(items.findBySnapshotIdOrderBySectionIdAscQuestionSequenceAsc(snapshotId)).thenReturn(List.of(item));
        when(item.getQuestionVersionId()).thenReturn(questionId);
        when(item.getMarks()).thenReturn(BigDecimal.TEN);
        when(item.getSectionId()).thenReturn(sectionId);
        if (examNegative && sectionNegative) when(item.getNegativeMarks()).thenReturn(BigDecimal.valueOf(2));
        when(grader.grade(any(), any(), any(), any(), any())).thenAnswer(invocation -> {
            List<QuestionGrader.Answer> answers = invocation.getArgument(3);
            assertThat(answers.getFirst().negativeMarks()).isEqualByComparingTo(BigDecimal.valueOf(expectedPenalty));
            return List.of(new QuestionGrader.GradeResult(questionId, BigDecimal.ZERO));
        });
        assertThat(service.gradePending(attempt.getId(), "service-token")).isTrue();
    }

    private ExamSettings settings(boolean autoSubmit) {
        ExamSettings value = ExamSettings.defaults(UUID.randomUUID());
        value.update(false, false, false, true, true, autoSubmit, 1, false, false, false,
                ResultVisibility.AFTER_PUBLICATION, LateEntryPolicy.DENY, 0, SessionRecoveryPolicy.RESUME);
        return value;
    }
}
