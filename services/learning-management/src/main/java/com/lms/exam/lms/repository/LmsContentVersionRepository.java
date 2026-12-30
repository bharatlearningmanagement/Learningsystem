package com.lms.exam.lms.repository;

import com.lms.exam.lms.entity.LmsContentVersion;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LmsContentVersionRepository extends JpaRepository<LmsContentVersion, UUID> {
    List<LmsContentVersion> findByUniversityIdAndContentIdOrderByVersionNumberDesc(UUID universityId, UUID contentId);
}
