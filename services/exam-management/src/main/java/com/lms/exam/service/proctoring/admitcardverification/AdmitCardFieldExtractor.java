package com.lms.exam.service.proctoring.admitcardverification;

/**
 * Pluggable hook for extracting admit-card fields (candidate name, enrolment number)
 * via OCR or a similar service, to assist manual reviewers. No implementation of this
 * interface may fabricate or guess field values: when extraction is unavailable, it
 * must honestly report {@code available = false} rather than return invented data.
 * Extracted fields are advisory only; matching them to the declared values is never
 * sufficient proof of admit card authenticity and must not bypass human review.
 */
public interface AdmitCardFieldExtractor {
    record ExtractionResult(boolean available, String extractedName, String extractedEnrolmentNumber) {
        public static ExtractionResult unavailable() {
            return new ExtractionResult(false, null, null);
        }
    }

    ExtractionResult extract(byte[] content, String contentType);
}
