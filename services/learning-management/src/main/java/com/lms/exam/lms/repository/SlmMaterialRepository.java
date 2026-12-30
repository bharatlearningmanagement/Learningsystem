package com.lms.exam.lms.repository;

import com.lms.exam.lms.entity.SlmMaterial;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SlmMaterialRepository extends JpaRepository<SlmMaterial, UUID> {
    Optional<SlmMaterial> findByUniversityIdAndId(UUID universityId, UUID id);
    boolean existsByUniversityIdAndSlmCode(UUID universityId, String slmCode);
    Page<SlmMaterial> findByUniversityId(UUID universityId, Pageable pageable);
    Page<SlmMaterial> findByUniversityIdAndApprovalStatus(UUID universityId, String approvalStatus, Pageable pageable);
    List<SlmMaterial> findByUniversityIdAndProgrammeStructureIdAndSemesterIdAndApprovalStatus(
            UUID universityId, UUID programmeStructureId, UUID semesterId, String approvalStatus);
    long countByUniversityIdAndApprovalStatus(UUID universityId, String approvalStatus);
    long countByUniversityIdAndProgrammeStructureIdAndSemesterIdAndSubjectIdAndApprovalStatus(
            UUID universityId, UUID programmeStructureId, UUID semesterId, UUID subjectId, String approvalStatus);
}
