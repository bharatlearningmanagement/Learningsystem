package com.lms.exam.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "exam_sections")
public class ExamSection {
    @Id
    private UUID id;
    @Column(name = "exam_id", nullable = false, updatable = false)
    private UUID examId;
    @Column(name = "section_name", nullable = false)
    private String name;
    private String description;
    @Column(name = "sequence_no", nullable = false)
    private int sequence;
    @Column(name = "duration_minutes")
    private Integer durationMinutes;
    @Column(name = "negative_marking", nullable = false)
    private boolean negativeMarking;
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ExamSection() {
    }

    public static ExamSection create(
            UUID examId, String name, String description, int sequence, Integer durationMinutes,
            boolean negativeMarking) {
        ExamSection section = new ExamSection();
        section.id = UUID.randomUUID();
        section.examId = examId;
        section.update(name, description, sequence, durationMinutes, negativeMarking);
        return section;
    }

    public void update(String name, String description, int sequence, Integer durationMinutes,
                       boolean negativeMarking) {
        this.name = name;
        this.description = description;
        this.sequence = sequence;
        this.durationMinutes = durationMinutes;
        this.negativeMarking = negativeMarking;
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
    public String getName() { return name; }
    public String getDescription() { return description; }
    public int getSequence() { return sequence; }
    public Integer getDurationMinutes() { return durationMinutes; }
    public boolean isNegativeMarking() { return negativeMarking; }
}
