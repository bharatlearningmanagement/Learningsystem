package com.lms.exam.admission.repository;

import com.lms.exam.admission.entity.AdmissionVerification;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface AdmissionVerificationRepository extends JpaRepository<AdmissionVerification, UUID> {
    List<AdmissionVerification> findByApplicationIdAndUniversityIdOrderByDecidedAtDesc(UUID applicationId, UUID universityId);
}
