package com.lms.exam.admission.repository;

import com.lms.exam.admission.entity.AdmissionApprovalHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AdmissionApprovalHistoryRepository extends JpaRepository<AdmissionApprovalHistory, UUID> {
    List<AdmissionApprovalHistory> findByApplicationIdAndUniversityIdOrderByOccurredAtAsc(UUID applicationId, UUID universityId);
}
