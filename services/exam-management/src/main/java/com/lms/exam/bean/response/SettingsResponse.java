package com.lms.exam.bean.response;

import java.util.UUID;

public record SettingsResponse(
        UUID examId,
        boolean shuffleQuestions,
        boolean shuffleOptions,
        boolean negativeMarking,
        boolean allowBackNavigation,
        boolean allowMarkForReview,
        boolean autoSubmit,
        int maxAttempts,
        boolean webcamRequired,
        boolean screenSharingRequired,
        boolean tabChangeMonitoring,
        String resultVisibility,
        String lateEntryPolicy,
        int lateEntryGraceMinutes,
        String sessionRecoveryPolicy) {
}
