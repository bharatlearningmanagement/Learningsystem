package com.lms.exam.lms.repository;

import com.lms.exam.lms.entity.LmsContent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LmsContentRepository extends JpaRepository<LmsContent, UUID> {
    Optional<LmsContent> findByUniversityIdAndId(UUID universityId, UUID id);
    Page<LmsContent> findByUniversityId(UUID universityId, Pageable pageable);
    List<LmsContent> findByUniversityIdAndProgrammeStructureIdAndSemesterIdAndStatusOrderByUnitNumberAsc(
            UUID universityId, UUID programmeStructureId, UUID semesterId, String status);
    long countByUniversityIdAndStatus(UUID universityId, String status);
    long countByUniversityIdAndProgrammeStructureIdAndSemesterIdAndSubjectIdAndStatus(
            UUID universityId, UUID programmeStructureId, UUID semesterId, UUID subjectId, String status);
}
