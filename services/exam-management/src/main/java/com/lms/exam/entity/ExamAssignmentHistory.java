package com.lms.exam.entity;

import com.lms.exam.domain.AssignmentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
    @Enumerated(EnumType.STRING)
    @Column(name = "previous_status")
    private AssignmentStatus previousStatus;
    @Enumerated(EnumType.STRING)
    @Column(name = "new_status", nullable = false)
    private AssignmentStatus newStatus;
    @Column(name = "changed_by", nullable = false)
    private UUID changedBy;
    private String reason;
    @Column(name = "changed_at", nullable = false)
    private Instant changedAt;

    protected ExamAssignmentHistory() {
    }

    public static ExamAssignmentHistory create(
            UUID assignmentId, AssignmentStatus oldStatus, AssignmentStatus newStatus,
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
