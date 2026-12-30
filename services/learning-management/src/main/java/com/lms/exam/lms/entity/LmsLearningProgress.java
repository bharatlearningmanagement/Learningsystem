package com.lms.exam.lms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "lms_learning_progress")
@Getter @Setter @NoArgsConstructor
public class LmsLearningProgress {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "university_id", nullable = false)
    private UUID universityId;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @Column(name = "programme_structure_id", nullable = false)
    private UUID programmeStructureId;

    @Column(name = "semester_id", nullable = false)
    private UUID semesterId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(name = "item_type", nullable = false, length = 24)
    private String itemType;

    @Column(name = "item_id", nullable = false)
    private UUID itemId;

    @Column(name = "reflection_note", length = 1000)
    private String reflectionNote;

    @Column(name = "completed_at", nullable = false)
    private Instant completedAt = Instant.now();
}
