package com.lms.exam.entity;

import com.lms.exam.domain.AttemptStatus;
import com.lms.exam.domain.GradingStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.Set;
import java.util.HashSet;

@Entity
@Table(name = "exam_attempts")
public class ExamAttempt {
    @Id
    private UUID id;
    @Column(name = "assignment_id", nullable = false, updatable = false)
    private UUID assignmentId;
    @Column(name = "exam_id", nullable = false, updatable = false)
    private UUID examId;
    @Column(name = "paper_snapshot_id", nullable = false, updatable = false)
    private UUID paperSnapshotId;
    @Column(name = "candidate_id", nullable = false, updatable = false)
    private UUID candidateId;
    @Column(name = "attempt_number", nullable = false, updatable = false)
    private int attemptNumber;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private AttemptStatus status = AttemptStatus.IN_PROGRESS;
    @Enumerated(EnumType.STRING)
    @Column(name = "grading_status", nullable = false)
    private GradingStatus gradingStatus = GradingStatus.NOT_STARTED;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, String> answers = new HashMap<>();
    @Column(name = "current_question_version_id")
    private UUID currentQuestionVersionId;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "marked_for_review", nullable = false, columnDefinition = "jsonb")
    private Set<UUID> markedForReview = new HashSet<>();
    @Column(precision = 10, scale = 2)
    private BigDecimal score;
    @Column(name = "maximum_score", nullable = false, precision = 10, scale = 2)
    private BigDecimal maximumScore;
    @Column(name = "started_at", nullable = false, updatable = false)
    private Instant startedAt;
    @Column(name = "deadline_at", nullable = false, updatable = false)
    private Instant deadlineAt;
    @Column(name = "submitted_at")
    private Instant submittedAt;
    @Version
    private long version;

    protected ExamAttempt() {
    }

    public static ExamAttempt start(
            UUID assignmentId, UUID examId, UUID paperSnapshotId, UUID candidateId, int attemptNumber,
            BigDecimal maximumScore, Instant startedAt, Instant deadlineAt) {
        ExamAttempt attempt = new ExamAttempt();
        attempt.id = UUID.randomUUID();
        attempt.assignmentId = assignmentId;
        attempt.examId = examId;
        attempt.paperSnapshotId = paperSnapshotId;
        attempt.candidateId = candidateId;
        attempt.attemptNumber = attemptNumber;
        attempt.maximumScore = maximumScore;
        attempt.startedAt = startedAt;
        attempt.deadlineAt = deadlineAt;
        return attempt;
    }

    public void saveAnswer(UUID questionVersionId, String answer) {
        Map<String, String> updated = new HashMap<>(answers);
        updated.put(questionVersionId.toString(), answer);
        answers = updated;
    }

    public void navigateTo(UUID questionVersionId) {
        currentQuestionVersionId = questionVersionId;
    }

    public void setMarkedForReview(UUID questionVersionId, boolean marked) {
        Set<UUID> updated = new HashSet<>(markedForReview);
        if (marked) updated.add(questionVersionId);
        else updated.remove(questionVersionId);
        markedForReview = updated;
    }

    public void submit(Instant submittedAt) {
        status = AttemptStatus.SUBMITTED;
        gradingStatus = GradingStatus.PENDING;
        this.submittedAt = submittedAt;
    }

    public void expire() {
        status = AttemptStatus.EXPIRED;
    }

    public void completeGrading(BigDecimal score) {
        this.score = score;
        gradingStatus = GradingStatus.COMPLETE;
    }

    public UUID getId() { return id; }
    public UUID getAssignmentId() { return assignmentId; }
    public UUID getExamId() { return examId; }
    public UUID getPaperSnapshotId() { return paperSnapshotId; }
    public UUID getCandidateId() { return candidateId; }
    public int getAttemptNumber() { return attemptNumber; }
    public AttemptStatus getStatus() { return status; }
    public GradingStatus getGradingStatus() { return gradingStatus; }
    public Map<String, String> getAnswers() { return Map.copyOf(answers); }
    public UUID getCurrentQuestionVersionId() { return currentQuestionVersionId; }
    public Set<UUID> getMarkedForReview() { return Set.copyOf(markedForReview); }
    public BigDecimal getScore() { return score; }
    public BigDecimal getMaximumScore() { return maximumScore; }
    public Instant getStartedAt() { return startedAt; }
    public Instant getDeadlineAt() { return deadlineAt; }
    public Instant getSubmittedAt() { return submittedAt; }
    public long getVersion() { return version; }
}
