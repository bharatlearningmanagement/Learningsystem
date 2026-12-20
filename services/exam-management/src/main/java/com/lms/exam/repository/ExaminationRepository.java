package com.lms.exam.repository;

import com.lms.exam.entity.Examination;
import com.lms.exam.domain.ExamStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;
import java.util.UUID;

public interface ExaminationRepository extends JpaRepository<Examination, UUID>,
        JpaSpecificationExecutor<Examination> {
    Optional<Examination> findByIdAndOrganisationId(UUID id, UUID organisationId);

    Page<Examination> findByOrganisationId(UUID organisationId, Pageable pageable);

    Page<Examination> findByOrganisationIdAndStatus(
            UUID organisationId, ExamStatus status, Pageable pageable);

    Page<Examination> findByOrganisationIdAndCreatedBy(UUID organisationId, UUID createdBy, Pageable pageable);

    Page<Examination> findByOrganisationIdAndCreatedByAndStatus(
            UUID organisationId, UUID createdBy, ExamStatus status, Pageable pageable);
}
