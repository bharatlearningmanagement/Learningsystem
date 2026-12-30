package com.lms.exam.lms.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "slm_dispatches")
@Getter @Setter @NoArgsConstructor
public class SlmDispatch {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "university_id", nullable = false)
    private UUID universityId;

    @Column(name = "slm_id", nullable = false)
    private UUID slmId;

    @Column(name = "student_id", nullable = false)
    private UUID studentId;

    @Column(name = "enrolment_code", nullable = false, length = 80)
    private String enrolmentCode;

    @Column(name = "dispatch_mode", nullable = false, length = 24)
    private String dispatchMode;

    @Column(name = "dispatch_status", nullable = false, length = 24)
    private String dispatchStatus = "PENDING";

    @Column(name = "tracking_reference", length = 120)
    private String trackingReference;

    @Column(name = "courier_name", length = 120)
    private String courierName;

    @Column(name = "dispatch_address", length = 500)
    private String dispatchAddress;

    @Column(name = "dispatched_at")
    private Instant dispatchedAt;

    @Column(name = "delivered_at")
    private Instant deliveredAt;

    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;

    @Column(length = 500)
    private String remarks;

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
