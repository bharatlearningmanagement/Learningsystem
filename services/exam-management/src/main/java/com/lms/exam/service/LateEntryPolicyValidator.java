package com.lms.exam.service;

import com.lms.exam.application.ApiException;
import com.lms.exam.domain.LateEntryPolicy;
import com.lms.exam.entity.ExamSchedule;
import com.lms.exam.entity.ExamSettings;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

@Component
public class LateEntryPolicyValidator {
    private final Duration startGrace;

    public LateEntryPolicyValidator(@Value("${exam.attempts.start-grace-minutes:5}") long startGraceMinutes) {
        if (startGraceMinutes < 0 || startGraceMinutes > 1440) {
            throw new IllegalArgumentException("exam.attempts.start-grace-minutes must be between 0 and 1440");
        }
        this.startGrace = Duration.ofMinutes(startGraceMinutes);
    }

    public void validateNewAttempt(ExamSchedule schedule, ExamSettings settings, Instant now) {
        Duration allowedDelay = null;
        if (!schedule.isLateEntryAllowed() || settings.getLateEntryPolicy() == LateEntryPolicy.DENY) {
            allowedDelay = startGrace;
        }
        if (settings.getLateEntryPolicy() == LateEntryPolicy.ALLOW_WITH_GRACE) {
            Duration configuredGrace = Duration.ofMinutes(settings.getLateEntryGraceMinutes());
            if (allowedDelay == null || configuredGrace.compareTo(allowedDelay) < 0) {
                allowedDelay = configuredGrace;
            }
        }
        if (allowedDelay != null && now.isAfter(schedule.getStartTime().plus(allowedDelay))) {
            throw ApiException.conflict("The allowed examination entry period has ended");
        }
    }
}
