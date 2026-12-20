package com.sourcecode.exam.auth_service.repository;

import com.sourcecode.exam.auth_service.entity.CandidateGroup;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface CandidateGroupRepository extends JpaRepository<CandidateGroup, UUID> {
    List<CandidateGroup> findByOrganisationIdOrderByNameAsc(UUID organisationId);

    Optional<CandidateGroup> findByIdAndOrganisationId(UUID id, UUID organisationId);

    boolean existsByOrganisationIdAndNameIgnoreCase(UUID organisationId, String name);
}
