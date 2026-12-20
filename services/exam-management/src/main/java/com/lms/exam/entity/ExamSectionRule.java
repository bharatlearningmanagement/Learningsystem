package com.lms.exam.entity;

import com.lms.exam.domain.SectionSelectionMode;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "exam_section_rules")
public class ExamSectionRule {
    @Id
    private UUID id;
    @Column(name = "section_id", nullable = false, updatable = false, unique = true)
    private UUID sectionId;
    @Enumerated(EnumType.STRING)
    @Column(name = "selection_mode", nullable = false)
    private SectionSelectionMode selectionMode;
    @Column(name = "target_question_count", nullable = false)
    private int targetQuestionCount;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "filter_criteria", nullable = false, columnDefinition = "jsonb")
    private Map<String, String> filterCriteria = Map.of();
    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected ExamSectionRule() {
    }

    public static ExamSectionRule create(
            UUID sectionId, SectionSelectionMode selectionMode,
            int targetQuestionCount, Map<String, String> filterCriteria) {
        ExamSectionRule rule = new ExamSectionRule();
        rule.id = UUID.randomUUID();
        rule.sectionId = sectionId;
        rule.update(selectionMode, targetQuestionCount, filterCriteria);
        return rule;
    }

    public void update(
            SectionSelectionMode selectionMode, int targetQuestionCount, Map<String, String> filterCriteria) {
        this.selectionMode = selectionMode;
        this.targetQuestionCount = targetQuestionCount;
        this.filterCriteria = Map.copyOf(filterCriteria);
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
    public UUID getSectionId() { return sectionId; }
    public SectionSelectionMode getSelectionMode() { return selectionMode; }
    public int getTargetQuestionCount() { return targetQuestionCount; }
    public Map<String, String> getFilterCriteria() { return filterCriteria; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
