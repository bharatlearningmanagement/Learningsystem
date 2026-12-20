package com.lms.exam.entity;

import com.lms.exam.domain.PaperSnapshotStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "exam_paper_snapshots")
public class ExamPaperSnapshot {
    @Id
    private UUID id;
    @Column(name = "exam_id", nullable = false, updatable = false)
    private UUID examId;
    @Column(name = "version_no", nullable = false, updatable = false)
    private int versionNo;
    @Column(name = "content_hash", nullable = false)
    private String contentHash;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "selection_criteria", nullable = false, columnDefinition = "jsonb")
    private String selectionCriteria = "{}";
    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaperSnapshotStatus status = PaperSnapshotStatus.DRAFT;
    @Column(name = "created_by", nullable = false, updatable = false)
    private UUID createdBy;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "published_at")
    private Instant publishedAt;

    protected ExamPaperSnapshot() {
    }

    public static ExamPaperSnapshot create(UUID examId, int versionNo, UUID createdBy) {
        ExamPaperSnapshot snapshot = new ExamPaperSnapshot();
        snapshot.id = UUID.randomUUID();
        snapshot.examId = examId;
        snapshot.versionNo = versionNo;
        snapshot.createdBy = createdBy;
        snapshot.contentHash = "pending";
        return snapshot;
    }

    public void publish(String contentHash) {
        this.contentHash = contentHash;
        this.status = PaperSnapshotStatus.PUBLISHED;
        this.publishedAt = Instant.now();
    }

    public void setSelectionCriteria(String selectionCriteria) {
        if (status != PaperSnapshotStatus.DRAFT) {
            throw new IllegalStateException("Published paper snapshot criteria are immutable");
        }
        this.selectionCriteria = selectionCriteria;
    }

    @PrePersist
    void onCreate() { createdAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getExamId() { return examId; }
    public int getVersionNo() { return versionNo; }
    public String getContentHash() { return contentHash; }
    public String getSelectionCriteria() { return selectionCriteria; }
    public PaperSnapshotStatus getStatus() { return status; }
    public UUID getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getPublishedAt() { return publishedAt; }
}
