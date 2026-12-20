package com.lms.exam.service;

import com.lms.exam.entity.ExamAssignment;

import java.util.List;
import java.util.UUID;

public interface AssignmentService {
    ExamAssignment assign(UUID organisationId, UUID examId, UUID actorId,
                          boolean administrator, UUID candidateId, int maxAttempts);
    List<ExamAssignment> list(UUID organisationId, UUID examId, UUID actorId, boolean administrator);
}
