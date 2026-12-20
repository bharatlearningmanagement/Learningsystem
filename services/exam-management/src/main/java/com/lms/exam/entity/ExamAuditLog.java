package com.lms.exam.entity;

import com.fasterxml.jackson.databind.JsonNode;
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
@Table(name = "exam_audit_logs")
public class ExamAuditLog {
    @Id
    private UUID id;
    @Column(name = "exam_id")
    private UUID examId;
    @Column(nullable = false)
    private String action;
    @Column(name = "performed_by", nullable = false)
    private UUID performedBy;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "old_values", columnDefinition = "jsonb")
    private JsonNode oldValues;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "new_values", columnDefinition = "jsonb")
    private JsonNode newValues;
    @Column(name = "correlation_id")
    private UUID correlationId;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected ExamAuditLog() {
    }

    public static ExamAuditLog create(
            UUID examId, String action, UUID actorId, JsonNode oldValues,
            JsonNode newValues, UUID correlationId) {
        ExamAuditLog log = new ExamAuditLog();
        log.id = UUID.randomUUID();
        log.examId = examId;
        log.action = action;
        log.performedBy = actorId;
        log.oldValues = oldValues;
        log.newValues = newValues;
        log.correlationId = correlationId;
        return log;
    }

    @PrePersist
    void onCreate() { createdAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getExamId() { return examId; }
    public String getAction() { return action; }
    public UUID getPerformedBy() { return performedBy; }
    public JsonNode getOldValues() { return oldValues; }
    public JsonNode getNewValues() { return newValues; }
    public UUID getCorrelationId() { return correlationId; }
    public Instant getCreatedAt() { return createdAt; }
}
