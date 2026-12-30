package com.lms.exam.lms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "lms_activities")
@Getter @Setter @NoArgsConstructor
public class LmsActivity {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "university_id", nullable = false)
    private UUID universityId;

    @Column(name = "programme_structure_id", nullable = false)
    private UUID programmeStructureId;

    @Column(name = "semester_id", nullable = false)
    private UUID semesterId;

    @Column(name = "subject_id", nullable = false)
    private UUID subjectId;

    @Column(nullable = false, length = 240)
    private String title;

    @Column(name = "activity_type", nullable = false, length = 30)
    private String activityType;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String instructions;

    @Column(nullable = false)
    private boolean mandatory = true;

    @Column(name = "due_at")
    private Instant dueAt;

    @Column(nullable = false, length = 20)
    private String status = "PUBLISHED";

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "updated_by", nullable = false)
    private UUID updatedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Version
    private long version;
}
