package com.lms.exam.lms.repository;

import com.lms.exam.lms.entity.LmsStudentAccess;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LmsStudentAccessRepository extends JpaRepository<LmsStudentAccess, UUID> {
    Optional<LmsStudentAccess> findByUniversityIdAndId(UUID universityId, UUID id);
    Optional<LmsStudentAccess> findByUniversityIdAndStudentIdAndEnrolmentId(UUID universityId, UUID studentId, UUID enrolmentId);
    List<LmsStudentAccess> findByUniversityIdAndStudentId(UUID universityId, UUID studentId);
    Page<LmsStudentAccess> findByUniversityId(UUID universityId, Pageable pageable);
    long countByUniversityIdAndAccessStatus(UUID universityId, String accessStatus);
}
