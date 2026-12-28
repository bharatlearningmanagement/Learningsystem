package com.lms.exam.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "exam_assignment_history")
public class ExamAssignmentHistory {
    @Id
    private UUID id;
    @Column(name = "assignment_id", nullable = false)
    private UUID assignmentId;
    @Column(name = "previous_status")
    private String previousStatus;
    @Column(name = "new_status", nullable = false)
    private String newStatus;
    @Column(name = "changed_by", nullable = false)
    private UUID changedBy;
    private String reason;
    @Column(name = "changed_at", nullable = false)
    private Instant changedAt;

    protected ExamAssignmentHistory() {
    }

    public static ExamAssignmentHistory create(
            UUID assignmentId, String oldStatus, String newStatus,
            UUID actorId, String reason) {
        ExamAssignmentHistory history = new ExamAssignmentHistory();
        history.id = UUID.randomUUID();
        history.assignmentId = assignmentId;
        history.previousStatus = oldStatus;
        history.newStatus = newStatus;
        history.changedBy = actorId;
        history.reason = reason;
        history.changedAt = Instant.now();
        return history;
    }
}
