package com.lms.exam.entity;

import com.lms.exam.domain.ProctorEventType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import tools.jackson.databind.JsonNode;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "exam_proctor_events")
public class ExamProctorEvent {
    @Id
    private UUID id;
    @Column(name = "attempt_id", nullable = false, updatable = false)
    private UUID attemptId;
    @Enumerated(EnumType.STRING)
    @Column(name = "event_type", nullable = false, updatable = false)
    private ProctorEventType eventType;
    @Column(name = "occurred_at", nullable = false, updatable = false)
    private Instant occurredAt;
    @Column(name = "received_at", nullable = false, updatable = false)
    private Instant receivedAt;
    @Column(name = "acknowledged_at")
    private Instant acknowledgedAt;
    @Column(name = "acknowledged_by")
    private UUID acknowledgedBy;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private Map<String, String> metadata;

    protected ExamProctorEvent() {
    }

    public static ExamProctorEvent create(
            UUID attemptId, ProctorEventType eventType, Instant occurredAt, JsonNode metadata) {
        ExamProctorEvent event = new ExamProctorEvent();
        event.id = UUID.randomUUID();
        event.attemptId = attemptId;
        event.eventType = eventType;
        event.occurredAt = occurredAt;
        event.metadata = new LinkedHashMap<>();
        metadata.properties().forEach(entry -> event.metadata.put(entry.getKey(),
                entry.getValue().isString() ? entry.getValue().stringValue() : entry.getValue().toString()));
        return event;
    }

    @PrePersist
    void onCreate() { receivedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getAttemptId() { return attemptId; }
    public ProctorEventType getEventType() { return eventType; }
    public Instant getOccurredAt() { return occurredAt; }
    public Instant getReceivedAt() { return receivedAt; }
    public Map<String, String> getMetadata() { return Map.copyOf(metadata); }
    public boolean acknowledge(UUID actorId) {
        if (acknowledgedAt != null) return false;
        acknowledgedAt = Instant.now();
        acknowledgedBy = actorId;
        return true;
    }
}
