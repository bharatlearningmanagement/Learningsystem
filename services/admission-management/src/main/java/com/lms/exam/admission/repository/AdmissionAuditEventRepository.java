package com.lms.exam.admission.repository;

import com.lms.exam.admission.entity.AdmissionAuditEvent;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AdmissionAuditEventRepository extends JpaRepository<AdmissionAuditEvent, UUID> {
    List<AdmissionAuditEvent> findByApplicationIdAndUniversityIdOrderByOccurredAtDesc(UUID applicationId, UUID universityId);
}
