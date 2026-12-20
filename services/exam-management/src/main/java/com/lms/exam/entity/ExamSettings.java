package com.lms.exam.entity;

import com.lms.exam.domain.LateEntryPolicy;
import com.lms.exam.domain.ResultVisibility;
import com.lms.exam.domain.SessionRecoveryPolicy;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "exam_settings")
public class ExamSettings {
    @Id
    private UUID id;
    @Column(name = "exam_id", nullable = false, unique = true, updatable = false)
    private UUID examId;
    @Column(name = "shuffle_questions", nullable = false)
    private boolean shuffleQuestions;
    @Column(name = "shuffle_options", nullable = false)
    private boolean shuffleOptions;
    @Column(name = "negative_marking", nullable = false)
    private boolean negativeMarking;
    @Column(name = "allow_back_navigation", nullable = false)
    private boolean allowBackNavigation = true;
    @Column(name = "allow_mark_for_review", nullable = false)
    private boolean allowMarkForReview = true;
    @Column(name = "auto_submit", nullable = false)
    private boolean autoSubmit = true;
    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts = 1;
    @Column(name = "webcam_required", nullable = false)
    private boolean webcamRequired;
    @Column(name = "screen_sharing_required", nullable = false)
    private boolean screenSharingRequired;
    @Column(name = "tab_change_monitoring", nullable = false)
    private boolean tabChangeMonitoring;
    @Enumerated(EnumType.STRING)
    @Column(name = "result_visibility", nullable = false)
    private ResultVisibility resultVisibility = ResultVisibility.AFTER_PUBLICATION;
    @Enumerated(EnumType.STRING)
    @Column(name = "late_entry_policy", nullable = false)
    private LateEntryPolicy lateEntryPolicy = LateEntryPolicy.DENY;
    @Column(name = "late_entry_grace_minutes", nullable = false)
    private int lateEntryGraceMinutes;
    @Enumerated(EnumType.STRING)
    @Column(name = "session_recovery_policy", nullable = false)
    private SessionRecoveryPolicy sessionRecoveryPolicy = SessionRecoveryPolicy.RESUME;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ExamSettings() {
    }

    public static ExamSettings defaults(UUID examId) {
        ExamSettings settings = new ExamSettings();
        settings.id = UUID.randomUUID();
        settings.examId = examId;
        return settings;
    }

    public void update(
            boolean shuffleQuestions, boolean shuffleOptions, boolean negativeMarking,
            boolean allowBackNavigation, boolean allowMarkForReview, boolean autoSubmit,
            int maxAttempts, boolean webcamRequired, boolean screenSharingRequired,
            boolean tabChangeMonitoring, ResultVisibility resultVisibility,
            LateEntryPolicy lateEntryPolicy, int lateEntryGraceMinutes,
            SessionRecoveryPolicy sessionRecoveryPolicy) {
        this.shuffleQuestions = shuffleQuestions;
        this.shuffleOptions = shuffleOptions;
        this.negativeMarking = negativeMarking;
        this.allowBackNavigation = allowBackNavigation;
        this.allowMarkForReview = allowMarkForReview;
        this.autoSubmit = autoSubmit;
        this.maxAttempts = maxAttempts;
        this.webcamRequired = webcamRequired;
        this.screenSharingRequired = screenSharingRequired;
        this.tabChangeMonitoring = tabChangeMonitoring;
        this.resultVisibility = resultVisibility;
        this.lateEntryPolicy = lateEntryPolicy;
        this.lateEntryGraceMinutes = lateEntryGraceMinutes;
        this.sessionRecoveryPolicy = sessionRecoveryPolicy;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() { updatedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getExamId() { return examId; }
    public boolean isShuffleQuestions() { return shuffleQuestions; }
    public boolean isShuffleOptions() { return shuffleOptions; }
    public boolean isNegativeMarking() { return negativeMarking; }
    public boolean isAllowBackNavigation() { return allowBackNavigation; }
    public boolean isAllowMarkForReview() { return allowMarkForReview; }
    public boolean isAutoSubmit() { return autoSubmit; }
    public int getMaxAttempts() { return maxAttempts; }
    public boolean isWebcamRequired() { return webcamRequired; }
    public boolean isScreenSharingRequired() { return screenSharingRequired; }
    public boolean isTabChangeMonitoring() { return tabChangeMonitoring; }
    public ResultVisibility getResultVisibility() { return resultVisibility; }
    public LateEntryPolicy getLateEntryPolicy() { return lateEntryPolicy; }
    public int getLateEntryGraceMinutes() { return lateEntryGraceMinutes; }
    public SessionRecoveryPolicy getSessionRecoveryPolicy() { return sessionRecoveryPolicy; }
}
