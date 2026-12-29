package com.lms.exam.admission.repository;

import com.lms.exam.admission.entity.AdmissionApplicant;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface AdmissionApplicantRepository extends JpaRepository<AdmissionApplicant, UUID> {
    Optional<AdmissionApplicant> findByApplicationIdAndUniversityId(UUID applicationId, UUID universityId);
}
