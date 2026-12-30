package com.lms.exam.lms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "lms_student_access")
@Getter @Setter @NoArgsConstructor
public class LmsStudentAccess {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "university_id", nullable = false)
    private UUID universityId;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @Column(name = "enrolment_id", nullable = false)
    private UUID enrolmentId;

    @Column(name = "enrolment_code", nullable = false, length = 80)
    private String enrolmentCode;

    @Column(name = "admission_ref", length = 80)
    private String admissionRef;

    @Column(name = "programme_structure_id", nullable = false)
    private UUID programmeStructureId;

    @Column(name = "semester_id", nullable = false)
    private UUID semesterId;

    @Column(name = "access_status", nullable = false, length = 30)
    private String accessStatus = "ACTIVE";

    @Column(name = "hold_reason", length = 500)
    private String holdReason;

    @Column(name = "activated_by")
    private UUID activatedBy;

    @Column(name = "activated_at")
    private Instant activatedAt;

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
