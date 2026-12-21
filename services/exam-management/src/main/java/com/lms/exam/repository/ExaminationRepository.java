package com.lms.exam.repository;

import com.lms.exam.entity.Examination;
import com.lms.exam.domain.ExamStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.Optional;
import java.util.UUID;

public interface ExaminationRepository extends JpaRepository<Examination, UUID>,
        JpaSpecificationExecutor<Examination> {
    Optional<Examination> findByIdAndOrganisationId(UUID id, UUID organisationId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select exam from Examination exam where exam.id = :id")
    Optional<Examination> findLockedById(@Param("id") UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select exam from Examination exam where exam.id = :id and exam.organisationId = :organisationId")
    Optional<Examination> findLockedByIdAndOrganisationId(
            @Param("id") UUID id, @Param("organisationId") UUID organisationId);

    Page<Examination> findByOrganisationId(UUID organisationId, Pageable pageable);

    Page<Examination> findByOrganisationIdAndStatus(
            UUID organisationId, ExamStatus status, Pageable pageable);

    Page<Examination> findByOrganisationIdAndCreatedBy(UUID organisationId, UUID createdBy, Pageable pageable);

    Page<Examination> findByOrganisationIdAndCreatedByAndStatus(
            UUID organisationId, UUID createdBy, ExamStatus status, Pageable pageable);
}
