package com.lms.exam.service;

import com.lms.exam.entity.ExamAttempt;
import com.lms.exam.entity.Examination;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ExamResultPolicyTest {
    @Test
    void requiresBothThresholdsWithoutRoundingAndDoesNotGradePendingAttempts() {
        Examination exam = mock(Examination.class);
        when(exam.getPassingMarks()).thenReturn(new BigDecimal("5"));
        when(exam.getPassingPercentage()).thenReturn(new BigDecimal("60"));
        ExamAttempt attempt = ExamAttempt.start(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 1, new BigDecimal("10"), Instant.now(), Instant.now().plusSeconds(60));
        assertThat(ExamResultPolicy.outcome(attempt, exam)).isNull();
        attempt.completeGrading(new BigDecimal("5.99"));
        assertThat(ExamResultPolicy.outcome(attempt, exam)).isEqualTo("FAIL");
        attempt.completeGrading(new BigDecimal("6"));
        assertThat(ExamResultPolicy.outcome(attempt, exam)).isEqualTo("PASS");
        when(exam.getPassingMarks()).thenReturn(new BigDecimal("7"));
        assertThat(ExamResultPolicy.outcome(attempt, exam)).isEqualTo("FAIL");
        when(exam.getPassingMarks()).thenReturn(new BigDecimal("5"));
        when(exam.getPassingPercentage()).thenReturn(null);
        assertThat(ExamResultPolicy.outcome(attempt, exam)).isEqualTo("PASS");
    }

    @Test
    void percentageCannotBeCalculatedForZeroMaximum() {
        Examination exam = mock(Examination.class);
        when(exam.getPassingMarks()).thenReturn(BigDecimal.ZERO);
        when(exam.getPassingPercentage()).thenReturn(BigDecimal.ZERO);
        ExamAttempt attempt = ExamAttempt.start(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                UUID.randomUUID(), 1, BigDecimal.ZERO, Instant.now(), Instant.now().plusSeconds(60));
        attempt.completeGrading(BigDecimal.ZERO);
        assertThat(ExamResultPolicy.outcome(attempt, exam)).isEqualTo("FAIL");
    }
}
