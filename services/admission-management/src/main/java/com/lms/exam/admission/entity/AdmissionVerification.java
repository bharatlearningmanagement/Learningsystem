package com.lms.exam.admission.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "admission_verification")
@Getter
@Setter
public class AdmissionVerification {

    @Id
    private UUID id;

    @Column(name = "application_id", nullable = false)
    private UUID applicationId;

    @Column(name = "university_id", nullable = false)
    private UUID universityId;

    @Column(name = "step_number", nullable = false)
    private int stepNumber;

    @Column(name = "verifier_role", nullable = false, length = 40)
    private String verifierRole;

    @Column(name = "verifier_id", nullable = false)
    private UUID verifierId;

    @Column(name = "decision", nullable = false, length = 40)
    private String decision;

    @Column(name = "comments")
    private String comments;

    @Column(name = "decided_at", nullable = false)
    private Instant decidedAt;
}
