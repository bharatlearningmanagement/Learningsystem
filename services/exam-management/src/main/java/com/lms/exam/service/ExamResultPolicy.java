package com.lms.exam.service;

import com.lms.exam.domain.GradingStatus;
import com.lms.exam.entity.ExamAttempt;
import com.lms.exam.entity.Examination;

import java.math.BigDecimal;

public final class ExamResultPolicy {
    private ExamResultPolicy() {
    }

    public static String outcome(ExamAttempt attempt, Examination exam) {
        if (attempt.getGradingStatus() != GradingStatus.COMPLETE || attempt.getScore() == null) return null;
        boolean meetsMarks = attempt.getScore().compareTo(exam.getPassingMarks()) >= 0;
        BigDecimal percentage = exam.getPassingPercentage();
        boolean meetsPercentage = percentage == null
                || (attempt.getMaximumScore().signum() > 0
                    && attempt.getScore().multiply(BigDecimal.valueOf(100))
                        .compareTo(attempt.getMaximumScore().multiply(percentage)) >= 0);
        return meetsMarks && meetsPercentage ? "PASS" : "FAIL";
    }
}
