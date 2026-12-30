package com.lms.exam.lms.repository;

import com.lms.exam.lms.entity.LmsNotification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface LmsNotificationRepository extends JpaRepository<LmsNotification, UUID> {
    Page<LmsNotification> findByUniversityIdAndRecipientUserIdOrderByCreatedAtDesc(
            UUID universityId, UUID recipientUserId, Pageable pageable);
    Optional<LmsNotification> findByUniversityIdAndRecipientUserIdAndId(
            UUID universityId, UUID recipientUserId, UUID id);
    long countByUniversityIdAndRecipientUserIdAndReadFlagFalse(UUID universityId, UUID recipientUserId);
    java.util.List<LmsNotification> findByUniversityIdAndRecipientUserIdAndReadFlagFalse(UUID universityId, UUID recipientUserId);
}
