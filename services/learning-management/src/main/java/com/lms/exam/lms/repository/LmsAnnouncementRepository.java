package com.lms.exam.lms.repository;

import com.lms.exam.lms.entity.LmsAnnouncement;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface LmsAnnouncementRepository extends JpaRepository<LmsAnnouncement, UUID> {
    Optional<LmsAnnouncement> findByUniversityIdAndId(UUID universityId, UUID id);
    Page<LmsAnnouncement> findByUniversityIdOrderByPinnedDescPublishAtDesc(UUID universityId, Pageable pageable);
    List<LmsAnnouncement> findByUniversityIdAndStatusOrderByPinnedDescPublishAtDesc(UUID universityId, String status);
}
