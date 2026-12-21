package com.lms.exam.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "exam_examiner_delegations")
public class ExamExaminerDelegation {
    @Id
    private UUID id;
    @Column(name = "exam_id", nullable = false, updatable = false)
    private UUID examId;
    @Column(name = "examiner_id", nullable = false, updatable = false)
    private UUID examinerId;
    @Column(name = "granted_by", nullable = false, updatable = false)
    private UUID grantedBy;
    @Column(name = "granted_at", nullable = false, updatable = false)
    private Instant grantedAt;

    protected ExamExaminerDelegation() {
    }

    public static ExamExaminerDelegation create(UUID examId, UUID examinerId, UUID actorId) {
        ExamExaminerDelegation delegation = new ExamExaminerDelegation();
        delegation.id = UUID.randomUUID();
        delegation.examId = examId;
        delegation.examinerId = examinerId;
        delegation.grantedBy = actorId;
        delegation.grantedAt = Instant.now();
        return delegation;
    }

    public UUID getExamId() { return examId; }
    public UUID getExaminerId() { return examinerId; }
    public UUID getGrantedBy() { return grantedBy; }
    public Instant getGrantedAt() { return grantedAt; }
}
