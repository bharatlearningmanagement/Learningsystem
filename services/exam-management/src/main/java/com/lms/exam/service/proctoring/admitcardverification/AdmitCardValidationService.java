package com.lms.exam.service.proctoring.admitcardverification;

import java.util.List;
import java.util.UUID;

/**
 * Validates an uploaded admit card against authoritative registration data and
 * any available preliminary OCR extraction result.
 *
 * <p>OCR matching alone is NEVER treated as proof of admit card authenticity.
 * Human review remains mandatory for final approval.
 */
public interface AdmitCardValidationService {

    ValidationReport validate(
            UUID organisationId,
            UUID examId,
            UUID candidateId,
            String declaredName,
            String declaredEnrolmentNumber,
            AdmitCardFieldExtractor.ExtractionResult extraction);

    record ValidationReport(
            boolean registrationVerified,
            boolean extractionAvailable,
            boolean nameMatchesExtraction,
            boolean enrolmentMatchesExtraction,
            boolean requiresManualReview,
            List<String> findings) {}
}
