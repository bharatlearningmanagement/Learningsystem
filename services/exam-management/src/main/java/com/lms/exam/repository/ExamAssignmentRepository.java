package com.lms.exam.repository;

import com.lms.exam.domain.AssignmentStatus;
import com.lms.exam.entity.ExamAssignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExamAssignmentRepository extends JpaRepository<ExamAssignment, UUID> {
    List<ExamAssignment> findByExamIdOrderByAssignedAtDesc(UUID examId);
    List<ExamAssignment> findByCandidateIdAndStatusOrderByAssignedAtDesc(
            UUID candidateId, AssignmentStatus status);
    boolean existsByExamIdAndCandidateIdAndStatus(UUID examId, UUID candidateId, AssignmentStatus status);
    Optional<ExamAssignment> findByIdAndExamId(UUID id, UUID examId);
}
