package com.lms.exam.lms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "lms_assignments")
@Getter @Setter @NoArgsConstructor
public class LmsAssignment {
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

    @Column(nullable = false, columnDefinition = "TEXT")
    private String instructions;

    @Column(name = "assignment_type", nullable = false, length = 32)
    private String assignmentType = "INTERNAL_ASSIGNMENT";

    @Column(name = "max_marks", nullable = false, precision = 6, scale = 2)
    private BigDecimal maxMarks;

    @Column(name = "weightage_pct", nullable = false, precision = 5, scale = 2)
    private BigDecimal weightagePct = BigDecimal.ZERO;

    @Column(name = "due_at")
    private Instant dueAt;

    @Column(name = "allow_late_submission", nullable = false)
    private boolean allowLateSubmission;

    @Column(name = "allow_resubmission", nullable = false)
    private boolean allowResubmission = true;

    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts = 2;

    @Column(name = "attachment_object_key", length = 600)
    private String attachmentObjectKey;

    @Column(name = "attachment_file_name", length = 255)
    private String attachmentFileName;

    @Column(nullable = false, length = 24)
    private String status = "DRAFT";

    @Column(name = "published_at")
    private Instant publishedAt;

    @Column(name = "published_by")
    private UUID publishedBy;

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
