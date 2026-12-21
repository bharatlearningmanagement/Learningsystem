package com.lms.exam.service;

import com.lms.exam.application.ApiException;
import com.lms.exam.domain.ExamStatus;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

@Component
public class ExamLifecyclePolicy {
    private static final Map<ExamStatus, Set<ExamStatus>> TRANSITIONS = Map.of(
            ExamStatus.DRAFT, Set.of(ExamStatus.READY_FOR_REVIEW),
            ExamStatus.READY_FOR_REVIEW, Set.of(ExamStatus.APPROVED, ExamStatus.DRAFT),
            ExamStatus.APPROVED, Set.of(ExamStatus.PUBLISHED, ExamStatus.DRAFT),
            ExamStatus.PUBLISHED, Set.of(ExamStatus.CLOSED, ExamStatus.CANCELLED),
            ExamStatus.CLOSED, Set.of(ExamStatus.ARCHIVED));

    public void validate(ExamStatus current, ExamStatus target) {
        if (!TRANSITIONS.getOrDefault(current, Set.of()).contains(target)) {
            throw ApiException.conflict("Invalid examination transition: " + current + " -> " + target);
        }
    }
}
