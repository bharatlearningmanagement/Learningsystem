package com.lms.exam.service.proctoring.admitcardverification;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Candidate-facing admit card upload and own-status lookup, plus the field-extraction
 * hook used to help (but never replace) manual review. Validation of the uploaded
 * file itself (signature, size, malware scan) is delegated to the shared
 * {@code EvidenceUploadService}; this interface only covers admit-card-specific
 * orchestration: the {@code exam_admit_cards} row, resubmission rules, and extraction.
 */
public interface AdmitCardUploadService {
    record AdmitCard(UUID id, UUID examId, UUID candidateId, UUID evidenceId, String status,
            String declaredName, String declaredEnrolmentNumber, String extractionStatus,
            UUID reviewedBy, Instant reviewedAt, String reviewNotes, Instant createdAt,
            Instant updatedAt, long version) {}

    /**
     * Uploads a new admit card for the candidate's own exam entry. Creates the row on
     * first submission or resubmits (resetting to PENDING_REVIEW) after a prior
     * REJECTED verdict; throws if an admit card is already PENDING_REVIEW or APPROVED.
     */
    AdmitCard upload(UUID organisationId, UUID examId, UUID candidateId, String originalFilename,
            byte[] content, String declaredName, String declaredEnrolmentNumber);

    /** Returns the candidate's own admit card status for the exam, or empty if none submitted. */
    List<AdmitCard> findOwn(UUID organisationId, UUID examId, UUID candidateId);
}
