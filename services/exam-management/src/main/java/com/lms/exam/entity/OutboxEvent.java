package com.lms.exam.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "outbox_events")
public class OutboxEvent {
    @Id
    private UUID id;
    @Column(name = "aggregate_id", nullable = false)
    private UUID aggregateId;
    @Column(name = "event_type", nullable = false)
    private String eventType;
    @Column(name = "event_version", nullable = false)
    private int eventVersion = 1;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(nullable = false, columnDefinition = "jsonb")
    private String payload;
    @Column(name = "correlation_id", nullable = false)
    private UUID correlationId;
    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;
    @Column(name = "published_at")
    private Instant publishedAt;
    @Column(name = "next_attempt_at", nullable = false)
    private Instant nextAttemptAt;
    @Column(name = "retry_count", nullable = false)
    private int retryCount;
    @Column(name = "event_status", nullable = false)
    private String eventStatus = "PENDING";

    protected OutboxEvent() {
    }

    public static OutboxEvent create(
            UUID eventId, UUID aggregateId, String eventType, String payload, UUID correlationId) {
        OutboxEvent event = new OutboxEvent();
        event.id = eventId;
        event.aggregateId = aggregateId;
        event.eventType = eventType;
        event.payload = payload;
        event.correlationId = correlationId;
        return event;
    }

    @PrePersist
    void onCreate() {
        Instant now = Instant.now();
        occurredAt = now;
        createdAt = now;
        nextAttemptAt = now;
    }
}
