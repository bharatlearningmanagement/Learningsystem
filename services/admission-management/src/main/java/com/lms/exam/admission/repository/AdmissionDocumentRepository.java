package com.lms.exam.admission.repository;

import com.lms.exam.admission.entity.AdmissionDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface AdmissionDocumentRepository extends JpaRepository<AdmissionDocument, UUID> {
    List<AdmissionDocument> findByApplicationIdAndUniversityIdOrderByUploadedAtDesc(UUID applicationId, UUID universityId);
    Optional<AdmissionDocument> findByIdAndApplicationIdAndUniversityId(UUID id, UUID applicationId, UUID universityId);
    long countByApplicationIdAndUniversityId(UUID applicationId, UUID universityId);
}
