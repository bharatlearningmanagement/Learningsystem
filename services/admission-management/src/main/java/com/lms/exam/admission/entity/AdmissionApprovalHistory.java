package com.lms.exam.admission.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "admission_approval_history")
@Getter
@Setter
public class AdmissionApprovalHistory {

    @Id
    private UUID id;

    @Column(name = "application_id", nullable = false)
    private UUID applicationId;

    @Column(name = "university_id", nullable = false)
    private UUID universityId;

    @Column(name = "from_step", nullable = false)
    private int fromStep;

    @Column(name = "to_step", nullable = false)
    private int toStep;

    @Column(name = "from_status", nullable = false, length = 40)
    private String fromStatus;

    @Column(name = "to_status", nullable = false, length = 40)
    private String toStatus;

    @Column(name = "action", nullable = false, length = 60)
    private String action;

    @Column(name = "actor_id", nullable = false)
    private UUID actorId;

    @Column(name = "actor_role", nullable = false, length = 40)
    private String actorRole;

    @Column(name = "comments")
    private String comments;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;
}
