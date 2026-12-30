package com.lms.exam.lms.repository;

import com.lms.exam.lms.entity.LmsApprovalHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LmsApprovalHistoryRepository extends JpaRepository<LmsApprovalHistory, UUID> {
    List<LmsApprovalHistory> findByUniversityIdAndEntityTypeAndEntityIdOrderByOccurredAtAsc(
            UUID universityId, String entityType, UUID entityId);
}
