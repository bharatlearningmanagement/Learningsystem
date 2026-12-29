package com.lms.exam.admission.repository;

import com.lms.exam.admission.entity.AdmissionApplication;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AdmissionApplicationRepository extends JpaRepository<AdmissionApplication, UUID> {
    Optional<AdmissionApplication> findByIdAndUniversityId(UUID id, UUID universityId);
    List<AdmissionApplication> findByUniversityIdOrderByCreatedAtDesc(UUID universityId);
    List<AdmissionApplication> findByUniversityIdAndVendorIdOrderByCreatedAtDesc(UUID universityId, UUID vendorId);
    List<AdmissionApplication> findByUniversityIdAndTeamLeaderIdOrderByCreatedAtDesc(UUID universityId, UUID teamLeaderId);
    List<AdmissionApplication> findByUniversityIdAndConsultantIdOrderByCreatedAtDesc(UUID universityId, UUID consultantId);
    List<AdmissionApplication> findByUniversityIdAndStatusOrderByUpdatedAtAsc(UUID universityId, String status);
    long countByUniversityIdAndStatus(UUID universityId, String status);
    long countByUniversityId(UUID universityId);
}
