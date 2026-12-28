package com.lms.exam.service;

import com.lms.exam.entity.ExamSettings;
import java.util.UUID;

public interface SettingsService {
    ExamSettings get(UUID organisationId, UUID examId, UUID actorId, boolean administrator);
    ExamSettings update(UUID organisationId, UUID examId, UUID actorId,
                        boolean administrator, SettingsCommand command);
    void validate(SettingsCommand command);
    void validate(ExamSettings settings);
    void validateForExam(UUID organisationId, UUID examId, UUID actorId,
                         boolean administrator, SettingsCommand command);

    record SettingsCommand(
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
}
