package com.lms.exam.lms.repository;

import com.lms.exam.lms.entity.LmsSupportRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LmsSupportRequestRepository extends JpaRepository<LmsSupportRequest, UUID> {
    Optional<LmsSupportRequest> findByUniversityIdAndId(UUID universityId, UUID id);
    Page<LmsSupportRequest> findByUniversityIdAndStudentIdOrderByCreatedAtDesc(UUID universityId, UUID studentId, Pageable pageable);
    Page<LmsSupportRequest> findByUniversityIdOrderByCreatedAtDesc(UUID universityId, Pageable pageable);
    Page<LmsSupportRequest> findByUniversityIdAndStatusOrderByCreatedAtDesc(UUID universityId, String status, Pageable pageable);
    long countByUniversityIdAndStatus(UUID universityId, String status);
    List<LmsSupportRequest> findByUniversityIdAndStudentId(UUID universityId, UUID studentId);
}
