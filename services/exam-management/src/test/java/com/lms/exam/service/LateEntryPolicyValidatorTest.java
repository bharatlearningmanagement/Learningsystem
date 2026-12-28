package com.lms.exam.service;

import com.lms.exam.application.ApiException;
import com.lms.exam.entity.ExamSchedule;
import com.lms.exam.entity.ExamSettings;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LateEntryPolicyValidatorTest {
    private final Instant start = Instant.parse("2026-01-01T10:00:00Z");
    private final LateEntryPolicyValidator validator = new LateEntryPolicyValidator(5);

    @Test
    void disabledLateEntryAllowsConfiguredStartGrace() {
        var schedule = schedule(false);
        var settings = settings("ALLOW", 0);
        assertThatCode(() -> validator.validateNewAttempt(schedule, settings, start.plusSeconds(300)))
                .doesNotThrowAnyException();
        assertThatThrownBy(() -> validator.validateNewAttempt(schedule, settings, start.plusSeconds(301)))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void stricterScheduleOrSettingsGraceWins() {
        assertThatThrownBy(() -> validator.validateNewAttempt(
                schedule(false), settings("ALLOW_WITH_GRACE", 10), start.plusSeconds(301)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> validator.validateNewAttempt(
                schedule(true), settings("ALLOW_WITH_GRACE", 2), start.plusSeconds(121)))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> validator.validateNewAttempt(
                schedule(true), settings("DENY", 0), start.plusSeconds(301)))
                .isInstanceOf(ApiException.class);
        assertThatCode(() -> validator.validateNewAttempt(
                schedule(true), settings("ALLOW", 0), start.plusSeconds(3600)))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsInvalidStartGraceConfiguration() {
        assertThatThrownBy(() -> new LateEntryPolicyValidator(-1))
                .isInstanceOf(IllegalArgumentException.class);
    }

    private ExamSchedule schedule(boolean lateEntryAllowed) {
        return ExamSchedule.create(UUID.randomUUID(), start, start.plusSeconds(7200), "UTC", lateEntryAllowed);
    }

    private ExamSettings settings(String policy, int graceMinutes) {
        ExamSettings settings = ExamSettings.defaults(UUID.randomUUID());
        settings.update(false, false, false, true, true, false, 1, false, false, false,
                "AFTER_PUBLICATION", policy, graceMinutes, "RESUME");
        return settings;
    }
}
