package com.lms.exam.service;

import com.lms.exam.entity.ExamAssignment;

import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface AssignmentService {
    ExamAssignment assign(UUID organisationId, UUID examId, UUID actorId,
                          boolean administrator, UUID candidateId, int maxAttempts,
                          String accessToken, UUID correlationId);
    BulkAssignmentResult bulkAssign(UUID organisationId, UUID examId, UUID actorId,
                                    boolean administrator, List<UUID> candidateIds,
                                    int maxAttempts, String accessToken, UUID correlationId);
    BulkAssignmentResult assignGroup(UUID organisationId, UUID examId, UUID actorId,
                                     boolean administrator, UUID groupId, int maxAttempts,
                                     String accessToken, UUID correlationId);
    ExamAssignment cancel(UUID organisationId, UUID examId, UUID assignmentId, UUID actorId,
                          boolean administrator, UUID correlationId, String reason);
    List<ExamAssignment> list(UUID organisationId, UUID examId, UUID actorId, boolean administrator);
    Page<ExamAssignment> list(
            UUID organisationId, UUID examId, UUID actorId, boolean administrator, Pageable pageable);

    record BulkAssignmentResult(List<ExamAssignment> assigned, List<Rejection> rejected) {
        public record Rejection(UUID candidateId, String reason) {
        }
    }
}
