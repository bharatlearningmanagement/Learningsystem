package com.lms.exam.entity;

import com.lms.exam.domain.ExamMode;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.domain.ExamType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.SQLRestriction;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "examinations")
@SQLRestriction("deleted_at IS NULL")
public class Examination {

    @Id
    private UUID id;

    @Column(name = "organisation_id", nullable = false, updatable = false)
    private UUID organisationId;

    @Column(name = "university_id")
    private UUID universityId;

    @Column(name = "exam_code", nullable = false, length = 50)
    private String code;

    @Column(name = "exam_name", nullable = false, length = 255)
    private String name;

    private String description;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "category_id", nullable = false)
    private ExamCategory category;

    @Enumerated(EnumType.STRING)
    @Column(name = "exam_type", nullable = false, length = 30)
    private ExamType type;

    @Enumerated(EnumType.STRING)
    @Column(name = "exam_mode", nullable = false, length = 30)
    private ExamMode mode;

    @Column(name = "duration_minutes", nullable = false)
    private int durationMinutes;

    @Column(name = "passing_marks", nullable = false, precision = 10, scale = 2)
    private BigDecimal passingMarks;

    @Column(name = "passing_percentage", precision = 5, scale = 2)
    private BigDecimal passingPercentage;

    private String instructions;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ExamStatus status = ExamStatus.DRAFT;

    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;

    @Column(name = "submitted_by")
    private UUID submittedBy;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "reviewed_by")
    private UUID reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "approved_by")
    private UUID approvedBy;

    @Column(name = "approval_comment", length = 2000)
    private String approvalComment;

    @Column(name = "return_reason", length = 2000)
    private String returnReason;

    @Column(name = "published_by")
    private UUID publishedBy;

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "results_published_at")
    private Instant resultsPublishedAt;

    @Column(name = "published_paper_snapshot_id")
    private UUID publishedPaperSnapshotId;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Version
    @Column(nullable = false)
    private long version;

    protected Examination() {
    }

    public static Examination create(
            UUID organisationId, UUID createdBy, String code, String name, String description,
            ExamCategory category, ExamType type, ExamMode mode, int durationMinutes,
            BigDecimal passingMarks, BigDecimal passingPercentage, String instructions) {
        Examination exam = new Examination();
        exam.id = UUID.randomUUID();
        exam.organisationId = organisationId;
        exam.createdBy = createdBy;
        exam.code = code;
        exam.name = name;
        exam.description = description;
        exam.category = category;
        exam.type = type;
        exam.mode = mode;
        exam.durationMinutes = durationMinutes;
        exam.passingMarks = passingMarks;
        exam.passingPercentage = passingPercentage;
        exam.instructions = instructions;
        return exam;
    }

    public void update(String code, String name, String description, ExamCategory category, ExamType type,
                       ExamMode mode, int durationMinutes, BigDecimal passingMarks,
                       BigDecimal passingPercentage, String instructions) {
        this.code = code;
        this.name = name;
        this.description = description;
        this.category = category;
        this.type = type;
        this.mode = mode;
        this.durationMinutes = durationMinutes;
        this.passingMarks = passingMarks;
        this.passingPercentage = passingPercentage;
        this.instructions = instructions;
    }

    public void transition(ExamStatus status, UUID actor) {
        transition(status, actor, null);
    }

    public void transition(ExamStatus status, UUID actor, String reason) {
        Instant now = Instant.now();
        String trimmed = (reason == null || reason.isBlank()) ? null : reason.trim();
        this.status = status;
        if (status == ExamStatus.READY_FOR_REVIEW) {
            this.submittedBy = actor;
            this.submittedAt = now;
        }
        if (status == ExamStatus.APPROVED) {
            this.reviewedBy = actor;
            this.reviewedAt = now;
            this.approvedBy = actor;
            this.approvalComment = trimmed;
            this.returnReason = null;
        }
        if (status == ExamStatus.DRAFT) {
            this.reviewedBy = actor;
            this.reviewedAt = now;
            this.approvedBy = null;
            this.returnReason = trimmed;
        }
        if (status == ExamStatus.PUBLISHED) {
            this.publishedBy = actor;
            this.publishedAt = now;
        }
    }

    public void publish(UUID actor, UUID snapshotId) {
        transition(ExamStatus.PUBLISHED, actor);
        this.publishedPaperSnapshotId = snapshotId;
    }

    public void publishPaperRevision(UUID snapshotId) {
        if (status != ExamStatus.PUBLISHED) {
            throw new IllegalStateException("Only a published examination can have a paper revision");
        }
        this.publishedPaperSnapshotId = snapshotId;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    void onUpdate() {
        updatedAt = Instant.now();
    }

    public UUID getId() { return id; }
    public UUID getOrganisationId() { return organisationId; }
    public UUID getUniversityId() { return universityId; }
    public void assignUniversity(UUID universityId) { this.universityId = universityId; }
    public String getCode() { return code; }
    public String getName() { return name; }
    public String getDescription() { return description; }
    public ExamCategory getCategory() { return category; }
    public ExamType getType() { return type; }
    public ExamMode getMode() { return mode; }
    public int getDurationMinutes() { return durationMinutes; }
    public BigDecimal getPassingMarks() { return passingMarks; }
    public BigDecimal getPassingPercentage() { return passingPercentage; }
    public String getInstructions() { return instructions; }
    public ExamStatus getStatus() { return status; }
    public UUID getCreatedBy() { return createdBy; }
    public UUID getSubmittedBy() { return submittedBy; }
    public Instant getSubmittedAt() { return submittedAt; }
    public UUID getReviewedBy() { return reviewedBy; }
    public Instant getReviewedAt() { return reviewedAt; }
    public UUID getApprovedBy() { return approvedBy; }
    public String getApprovalComment() { return approvalComment; }
    public String getReturnReason() { return returnReason; }
    public UUID getPublishedBy() { return publishedBy; }
    public Instant getPublishedAt() { return publishedAt; }
    public UUID getPublishedPaperSnapshotId() { return publishedPaperSnapshotId; }
    public Instant getResultsPublishedAt() { return resultsPublishedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
    public long getVersion() { return version; }

    public void publishResults(Instant publishedAt) {
        this.resultsPublishedAt = publishedAt;
    }

    public void deleteDraft() {
        if (status != ExamStatus.DRAFT) {
            throw new IllegalStateException("Only draft examinations can be deleted");
        }
        deletedAt = Instant.now();
    }
}
