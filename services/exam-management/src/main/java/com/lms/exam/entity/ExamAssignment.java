package com.lms.exam.entity;

import com.lms.exam.domain.AssignmentStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "exam_assignments")
public class ExamAssignment {
    @Id
    private UUID id;
    @Column(name = "exam_id", nullable = false, updatable = false)
    private UUID examId;
    @Column(name = "candidate_id", nullable = false, updatable = false)
    private UUID candidateId;
    @Enumerated(EnumType.STRING)
    @Column(name = "assignment_status", nullable = false)
    private AssignmentStatus status = AssignmentStatus.ASSIGNED;
    @Column(name = "max_attempts", nullable = false)
    private int maxAttempts;
    @Column(name = "assigned_by", nullable = false, updatable = false)
    private UUID assignedBy;
    @Column(name = "assigned_at", nullable = false, updatable = false)
    private Instant assignedAt;

    protected ExamAssignment() {
    }

    public static ExamAssignment create(UUID examId, UUID candidateId, int maxAttempts, UUID assignedBy) {
        ExamAssignment assignment = new ExamAssignment();
        assignment.id = UUID.randomUUID();
        assignment.examId = examId;
        assignment.candidateId = candidateId;
        assignment.maxAttempts = maxAttempts;
        assignment.assignedBy = assignedBy;
        return assignment;
    }

    public void changeStatus(AssignmentStatus status) { this.status = status; }

    @PrePersist
    void onCreate() { assignedAt = Instant.now(); }

    public UUID getId() { return id; }
    public UUID getExamId() { return examId; }
    public UUID getCandidateId() { return candidateId; }
    public AssignmentStatus getStatus() { return status; }
    public int getMaxAttempts() { return maxAttempts; }
    public UUID getAssignedBy() { return assignedBy; }
    public Instant getAssignedAt() { return assignedAt; }
}
