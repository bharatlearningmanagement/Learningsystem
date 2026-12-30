package com.lms.exam.lms.repository;

import com.lms.exam.lms.entity.LmsActivity;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LmsActivityRepository extends JpaRepository<LmsActivity, UUID> {
    Optional<LmsActivity> findByUniversityIdAndId(UUID universityId, UUID id);
    Page<LmsActivity> findByUniversityId(UUID universityId, Pageable pageable);
    List<LmsActivity> findByUniversityIdAndProgrammeStructureIdAndSemesterIdAndStatus(
            UUID universityId, UUID programmeStructureId, UUID semesterId, String status);
    long countByUniversityIdAndStatus(UUID universityId, String status);
    long countByUniversityIdAndProgrammeStructureIdAndSemesterIdAndSubjectIdAndStatus(
            UUID universityId, UUID programmeStructureId, UUID semesterId, UUID subjectId, String status);
}
