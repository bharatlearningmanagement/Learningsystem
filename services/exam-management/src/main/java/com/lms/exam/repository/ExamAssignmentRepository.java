package com.lms.exam.repository;

import com.lms.exam.domain.AssignmentStatus;
import com.lms.exam.entity.ExamAssignment;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ExamAssignmentRepository extends JpaRepository<ExamAssignment, UUID> {
    List<ExamAssignment> findByExamIdOrderByAssignedAtDesc(UUID examId);
    Page<ExamAssignment> findByExamIdOrderByAssignedAtDesc(UUID examId, Pageable pageable);
    List<ExamAssignment> findByCandidateIdAndStatusOrderByAssignedAtDesc(
            UUID candidateId, AssignmentStatus status);
    boolean existsByExamIdAndCandidateIdAndStatus(UUID examId, UUID candidateId, AssignmentStatus status);
    Optional<ExamAssignment> findByExamIdAndCandidateIdAndStatus(
            UUID examId, UUID candidateId, AssignmentStatus status);
    Optional<ExamAssignment> findByIdAndExamId(UUID id, UUID examId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select assignment from ExamAssignment assignment "
            + "where assignment.examId = :examId and assignment.candidateId = :candidateId "
            + "and assignment.status = :status")
    Optional<ExamAssignment> findLockedActiveAssignment(
            @Param("examId") UUID examId,
            @Param("candidateId") UUID candidateId,
            @Param("status") AssignmentStatus status);
}
