package com.lms.exam.service.proctoring.evidence;

import java.time.Instant;
import java.util.UUID;

/**
 * Immutable view of a persisted {@code proctoring_evidence} row. The identity and
 * content fields (storage key, hash, type, size) never change after creation; only
 * {@code status}, {@code retentionExpiresAt}, {@code deletedAt} and {@code version}
 * can change, enforced in the database by {@code trg_proctoring_evidence_immutable}.
 */
public record EvidenceRecord(
        UUID id,
        UUID organisationId,
        EvidenceType evidenceType,
        UUID examId,
        UUID examAttemptId,
        UUID candidateId,
        UUID uploadedBy,
        String storageKey,
        String contentType,
        String originalFilename,
        long sizeBytes,
        String sha256Hash,
        String status,
        Instant retentionExpiresAt,
        Instant createdAt,
        Instant deletedAt,
        long version) {
}
