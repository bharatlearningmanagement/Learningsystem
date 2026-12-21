package com.lms.exam.bean.request;

import com.lms.exam.domain.LateEntryPolicy;
import com.lms.exam.domain.ResultVisibility;
import com.lms.exam.domain.SessionRecoveryPolicy;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.PositiveOrZero;

public record SettingsRequest(
        boolean shuffleQuestions,
        boolean shuffleOptions,
        boolean negativeMarking,
        boolean allowBackNavigation,
        boolean allowMarkForReview,
        boolean autoSubmit,
        @Positive int maxAttempts,
        boolean webcamRequired,
        boolean screenSharingRequired,
        boolean tabChangeMonitoring,
        @NotNull ResultVisibility resultVisibility,
        @NotNull LateEntryPolicy lateEntryPolicy,
        @PositiveOrZero int lateEntryGraceMinutes,
        @NotNull SessionRecoveryPolicy sessionRecoveryPolicy) {
}
