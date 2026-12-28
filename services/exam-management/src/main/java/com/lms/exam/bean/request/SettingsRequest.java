package com.lms.exam.bean.request;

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
        @NotNull String resultVisibility,
        @NotNull String lateEntryPolicy,
        @PositiveOrZero int lateEntryGraceMinutes,
        @NotNull String sessionRecoveryPolicy) {
}
