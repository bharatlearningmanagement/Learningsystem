package com.lms.exam.bean.response;

import com.lms.exam.domain.LateEntryPolicy;
import com.lms.exam.domain.ResultVisibility;
import com.lms.exam.domain.SessionRecoveryPolicy;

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
        ResultVisibility resultVisibility,
        LateEntryPolicy lateEntryPolicy,
        int lateEntryGraceMinutes,
        SessionRecoveryPolicy sessionRecoveryPolicy) {
}
