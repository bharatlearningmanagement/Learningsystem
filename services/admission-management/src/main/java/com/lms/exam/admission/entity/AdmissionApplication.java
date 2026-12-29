package com.lms.exam.admission.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "admission_application")
@Getter
@Setter
public class AdmissionApplication {

    @Id
    private UUID id;

    @Column(name = "university_id", nullable = false)
    private UUID universityId;

    @Column(name = "department_id")
    private UUID departmentId;

    @Column(name = "degree_id")
    private UUID degreeId;

    @Column(name = "programme_id", nullable = false)
    private UUID programmeId;

    @Column(name = "specialisation_id")
    private UUID specialisationId;

    @Column(name = "academic_session_id", nullable = false)
    private UUID academicSessionId;

    @Column(name = "application_ref", nullable = false, length = 64)
    private String applicationRef;

    @Column(name = "enrollment_number", length = 64)
    private String enrollmentNumber;

    @Column(name = "consultant_id")
    private UUID consultantId;

    @Column(name = "team_leader_id")
    private UUID teamLeaderId;

    @Column(name = "vendor_id", nullable = false)
    private UUID vendorId;

    @Column(name = "current_step", nullable = false)
    private int currentStep = 1;

    @Column(name = "status", nullable = false, length = 40)
    private String status = "DRAFT";

    @Column(name = "workflow_version", nullable = false)
    private int workflowVersion = 1;

    @Column(name = "locked_for_fee_payment", nullable = false)
    private boolean lockedForFeePayment = false;

    @Column(name = "submitted_at")
    private Instant submittedAt;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "verified_by")
    private UUID verifiedBy;

    @Column(name = "rejection_reason")
    private String rejectionReason;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "created_by", nullable = false)
    private UUID createdBy;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "updated_by", nullable = false)
    private UUID updatedBy;

    @Version
    @Column(name = "version", nullable = false)
    private long version;
}
