package com.lms.exam.lms.repository;

import com.lms.exam.lms.entity.LmsAuditEvent;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface LmsAuditEventRepository extends JpaRepository<LmsAuditEvent, UUID> {
    Page<LmsAuditEvent> findByUniversityIdOrderByOccurredAtDesc(UUID universityId, Pageable pageable);
}
