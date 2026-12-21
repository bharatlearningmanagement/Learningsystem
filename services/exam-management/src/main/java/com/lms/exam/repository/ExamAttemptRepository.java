package com.lms.exam.repository;

import com.lms.exam.domain.AttemptStatus;
import com.lms.exam.domain.GradingStatus;
import com.lms.exam.entity.ExamAttempt;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.util.Optional;
import java.time.Instant;
import java.util.UUID;
import java.util.List;

public interface ExamAttemptRepository extends JpaRepository<ExamAttempt, UUID> {
    Optional<ExamAttempt> findFirstByAssignmentIdAndStatusOrderByAttemptNumberDesc(
            UUID assignmentId, AttemptStatus status);
    Optional<ExamAttempt> findFirstByAssignmentIdOrderByAttemptNumberDesc(UUID assignmentId);
    Optional<ExamAttempt> findByIdAndCandidateId(UUID id, UUID candidateId);
    Page<ExamAttempt> findByCandidateIdOrderByStartedAtDesc(UUID candidateId, Pageable pageable);
    Page<ExamAttempt> findByExamIdAndStatus(UUID examId, AttemptStatus status, Pageable pageable);
    Optional<ExamAttempt> findByIdAndExamIdAndStatus(UUID id, UUID examId, AttemptStatus status);
    long countByAssignmentId(UUID assignmentId);
    long countByExamIdAndStatusAndGradingStatus(
            UUID examId, AttemptStatus status, GradingStatus gradingStatus);
    long countByExamIdAndStatus(UUID examId, AttemptStatus status);
    List<ExamAttempt> findByStatusAndDeadlineAtLessThanEqualOrderByDeadlineAtAsc(
            AttemptStatus status, Instant deadlineAt, Pageable pageable);
    List<ExamAttempt> findByStatusAndGradingStatusOrderByIdAsc(
            AttemptStatus status, GradingStatus gradingStatus, Pageable pageable);
    List<ExamAttempt> findByStatusAndGradingStatusAndIdGreaterThanOrderByIdAsc(
            AttemptStatus status, GradingStatus gradingStatus, UUID id, Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select attempt from ExamAttempt attempt where attempt.id = :id and attempt.candidateId = :candidateId")
    Optional<ExamAttempt> findLockedByIdAndCandidateId(
            @Param("id") UUID id, @Param("candidateId") UUID candidateId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select attempt from ExamAttempt attempt where attempt.id = :id")
    Optional<ExamAttempt> findLockedById(@Param("id") UUID id);
}
