package com.lms.exam.lms.repository;

import com.lms.exam.lms.entity.SlmDispatch;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface SlmDispatchRepository extends JpaRepository<SlmDispatch, UUID> {
    Optional<SlmDispatch> findByUniversityIdAndId(UUID universityId, UUID id);
    Optional<SlmDispatch> findByUniversityIdAndSlmIdAndStudentId(UUID universityId, UUID slmId, UUID studentId);
    List<SlmDispatch> findByUniversityIdAndStudentId(UUID universityId, UUID studentId);
    Page<SlmDispatch> findByUniversityId(UUID universityId, Pageable pageable);
    long countByUniversityIdAndDispatchStatus(UUID universityId, String dispatchStatus);
}
