package com.lms.exam.service;

import com.lms.exam.application.ApiException;
import com.lms.exam.domain.ExamStatus;
import org.junit.jupiter.api.Test;

import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ExamLifecyclePolicyTest {
    @Test
    void allowsOnlyTheSpecifiedTransitions() {
        var policy = new ExamLifecyclePolicy();
        Map<ExamStatus, Set<ExamStatus>> allowed = Map.of(
                ExamStatus.DRAFT, Set.of(ExamStatus.READY_FOR_REVIEW),
                ExamStatus.READY_FOR_REVIEW, Set.of(ExamStatus.APPROVED, ExamStatus.DRAFT),
                ExamStatus.APPROVED, Set.of(ExamStatus.PUBLISHED, ExamStatus.DRAFT),
                ExamStatus.PUBLISHED, Set.of(ExamStatus.CLOSED, ExamStatus.CANCELLED),
                ExamStatus.CLOSED, Set.of(ExamStatus.ARCHIVED));
        for (ExamStatus current : ExamStatus.values()) {
            for (ExamStatus target : ExamStatus.values()) {
                if (allowed.getOrDefault(current, Set.of()).contains(target)) {
                    assertThatCode(() -> policy.validate(current, target)).doesNotThrowAnyException();
                } else {
                    assertThatThrownBy(() -> policy.validate(current, target)).isInstanceOf(ApiException.class);
                }
            }
        }
    }
}
