package com.lms.exam.lms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "lms_support_requests")
@Getter @Setter @NoArgsConstructor
public class LmsSupportRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "university_id", nullable = false)
    private UUID universityId;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @Column(name = "enrolment_code", nullable = false, length = 80)
    private String enrolmentCode;

    @Column(name = "programme_structure_id", nullable = false)
    private UUID programmeStructureId;

    @Column(name = "semester_id", nullable = false)
    private UUID semesterId;

    @Column(name = "subject_id")
    private UUID subjectId;

    @Column(nullable = false, length = 32)
    private String category;

    @Column(name = "subject_line", nullable = false, length = 240)
    private String subjectLine;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, length = 16)
    private String priority = "NORMAL";

    @Column(nullable = false, length = 24)
    private String status = "OPEN";

    @Column(name = "assigned_to")
    private UUID assignedTo;

    @Column(name = "resolution_summary", length = 1000)
    private String resolutionSummary;

    @Column(name = "resolved_at")
    private Instant resolvedAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    @Version
    private long version;
}
