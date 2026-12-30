package com.lms.exam.lms.repository;

import com.lms.exam.lms.entity.LmsSupportResponse;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface LmsSupportResponseRepository extends JpaRepository<LmsSupportResponse, UUID> {
    List<LmsSupportResponse> findByUniversityIdAndRequestIdOrderByCreatedAtAsc(UUID universityId, UUID requestId);
}
