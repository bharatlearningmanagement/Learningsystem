package com.lms.exam.entity;

import com.lms.exam.domain.QuestionDifficulty;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "exam_paper_items")
public class ExamPaperItem {
    @Id
    private UUID id;
    @Column(name = "snapshot_id", nullable = false, updatable = false)
    private UUID snapshotId;
    @Column(name = "exam_id", nullable = false, updatable = false)
    private UUID examId;
    @Column(name = "section_id", nullable = false, updatable = false)
    private UUID sectionId;
    @Column(name = "question_version_id", nullable = false, updatable = false)
    private UUID questionVersionId;
    @Column(name = "question_sequence", nullable = false, updatable = false)
    private int questionSequence;
    @Enumerated(EnumType.STRING)
    private QuestionDifficulty difficulty;
    @Column(name = "question_type")
    private String questionType;
    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal marks;
    @Column(name = "negative_marks", nullable = false, precision = 10, scale = 2)
    private BigDecimal negativeMarks = BigDecimal.ZERO;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    protected ExamPaperItem() {
    }

    public static ExamPaperItem create(
            UUID snapshotId, UUID examId, UUID sectionId, UUID questionVersionId,
            int sequence, QuestionDifficulty difficulty, String questionType,
            BigDecimal marks, BigDecimal negativeMarks) {
        ExamPaperItem item = new ExamPaperItem();
        item.id = UUID.randomUUID();
        item.snapshotId = snapshotId;
        item.examId = examId;
        item.sectionId = sectionId;
        item.questionVersionId = questionVersionId;
        item.questionSequence = sequence;
        item.difficulty = difficulty;
        item.questionType = questionType;
        item.marks = marks;
        item.negativeMarks = negativeMarks == null ? BigDecimal.ZERO : negativeMarks;
        return item;
    }

    @PrePersist
    void onCreate() { createdAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getSnapshotId() { return snapshotId; }
    public UUID getExamId() { return examId; }
    public UUID getSectionId() { return sectionId; }
    public UUID getQuestionVersionId() { return questionVersionId; }
    public int getQuestionSequence() { return questionSequence; }
    public QuestionDifficulty getDifficulty() { return difficulty; }
    public String getQuestionType() { return questionType; }
    public BigDecimal getMarks() { return marks; }
    public BigDecimal getNegativeMarks() { return negativeMarks; }
}
