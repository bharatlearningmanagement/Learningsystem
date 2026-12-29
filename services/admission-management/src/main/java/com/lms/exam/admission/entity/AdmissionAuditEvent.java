package com.lms.exam.admission.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "admission_audit_event")
@Getter
@Setter
public class AdmissionAuditEvent {

    @Id
    private UUID id;

    @Column(name = "application_id")
    private UUID applicationId;

    @Column(name = "university_id", nullable = false)
    private UUID universityId;

    @Column(name = "actor_id", nullable = false)
    private UUID actorId;

    @Column(name = "actor_role", nullable = false, length = 40)
    private String actorRole;

    @Column(name = "event_type", nullable = false, length = 80)
    private String eventType;

    @Column(name = "previous_state", length = 40)
    private String previousState;

    @Column(name = "new_state", length = 40)
    private String newState;

    @Column(name = "correlation_id", length = 80)
    private String correlationId;

    @Column(name = "details")
    private String details;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;
}
