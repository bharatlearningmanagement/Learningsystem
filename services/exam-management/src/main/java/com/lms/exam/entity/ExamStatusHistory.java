package com.lms.exam.entity;

import com.lms.exam.domain.ExamStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "exam_status_history")
public class ExamStatusHistory {
    @Id
    private UUID id;

    @Column(name = "exam_id", nullable = false)
    private UUID examId;

    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status")
    private ExamStatus previousStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false)
    private ExamStatus newStatus;

    @Column(name = "changed_by", nullable = false)
    private UUID changedBy;

    private String reason;

    @Column(name = "changed_at", nullable = false)
    private Instant changedAt;

    protected ExamStatusHistory() {
    }

    public static ExamStatusHistory create(UUID examId, ExamStatus from, ExamStatus to, UUID actor, String reason) {
        ExamStatusHistory history = new ExamStatusHistory();
        history.id = UUID.randomUUID();
        history.examId = examId;
        history.previousStatus = from;
        history.newStatus = to;
        history.changedBy = actor;
        history.reason = reason;
        history.changedAt = Instant.now();
        return history;
    }
}
