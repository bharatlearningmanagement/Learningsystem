package com.lms.exam.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.util.UUID;

@Entity
@Table(name = "exam_paper_revisions")
public class ExamPaperRevision {
    @Id
    @Column(name = "snapshot_id")
    private UUID snapshotId;
    @Column(name = "exam_id", nullable = false, updatable = false)
    private UUID examId;
    @Column(name = "source_snapshot_id", nullable = false, updatable = false)
    private UUID sourceSnapshotId;

    protected ExamPaperRevision() {}

    public static ExamPaperRevision create(UUID snapshotId, UUID examId, UUID sourceSnapshotId) {
        ExamPaperRevision revision = new ExamPaperRevision();
        revision.snapshotId = snapshotId;
        revision.examId = examId;
        revision.sourceSnapshotId = sourceSnapshotId;
        return revision;
    }

    public UUID getSourceSnapshotId() { return sourceSnapshotId; }
}
