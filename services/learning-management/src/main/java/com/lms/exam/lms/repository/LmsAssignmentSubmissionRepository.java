package com.lms.exam.lms.repository;

import com.lms.exam.lms.entity.LmsAssignmentSubmission;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LmsAssignmentSubmissionRepository extends JpaRepository<LmsAssignmentSubmission, UUID> {
    Optional<LmsAssignmentSubmission> findByUniversityIdAndId(UUID universityId, UUID id);
    List<LmsAssignmentSubmission> findByUniversityIdAndAssignmentIdAndStudentIdOrderByAttemptNumberDesc(
            UUID universityId, UUID assignmentId, UUID studentId);
    List<LmsAssignmentSubmission> findByUniversityIdAndStudentId(UUID universityId, UUID studentId);
    Page<LmsAssignmentSubmission> findByUniversityIdAndAssignmentIdOrderBySubmittedAtDesc(
            UUID universityId, UUID assignmentId, Pageable pageable);
    List<LmsAssignmentSubmission> findByUniversityIdAndStatus(UUID universityId, String status);
    long countByUniversityIdAndStatus(UUID universityId, String status);
}
