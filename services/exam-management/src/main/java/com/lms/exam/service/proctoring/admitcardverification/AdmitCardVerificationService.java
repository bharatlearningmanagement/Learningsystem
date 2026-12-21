package com.lms.exam.service.proctoring.admitcardverification;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Administrator/proctor review of submitted admit cards: listing pending and
 * decided cards, approving or rejecting with an auditable notes trail, and reading
 * the full verification history for a given admit card.
 */
public interface AdmitCardVerificationService {
    List<AdmitCardUploadService.AdmitCard> list(UUID organisationId, UUID examId, int page, int size);

    List<AdmitCardVerification> history(UUID organisationId, UUID examId, UUID admitCardId, int page, int size);

    AdmitCardUploadService.AdmitCard review(UUID organisationId, UUID examId, UUID admitCardId, UUID actorId,
            long version, String status, String notes);

    record AdmitCardVerification(UUID id, UUID actorId, String action,
            String previousStatus, String newStatus, String notes, Instant occurredAt) {}
}
