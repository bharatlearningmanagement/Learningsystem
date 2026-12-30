package com.lms.exam.lms.repository;

import com.lms.exam.lms.entity.LmsAssignment;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LmsAssignmentRepository extends JpaRepository<LmsAssignment, UUID> {
    Optional<LmsAssignment> findByUniversityIdAndId(UUID universityId, UUID id);
    Page<LmsAssignment> findByUniversityId(UUID universityId, Pageable pageable);
    List<LmsAssignment> findByUniversityIdAndProgrammeStructureIdAndSemesterIdAndStatus(
            UUID universityId, UUID programmeStructureId, UUID semesterId, String status);
    long countByUniversityIdAndStatus(UUID universityId, String status);
    long countByUniversityIdAndProgrammeStructureIdAndSemesterIdAndSubjectIdAndStatus(
            UUID universityId, UUID programmeStructureId, UUID semesterId, UUID subjectId, String status);
}
