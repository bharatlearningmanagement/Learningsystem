package com.lms.exam.service.proctoring.evidence;

/**
 * Applies configurable retention policy to evidence: finds evidence past its
 * {@code retention_expires_at}, deletes the stored bytes, and marks the row
 * {@code DELETED} (rows themselves are never physically removed; the immutability
 * trigger on {@code proctoring_evidence} forbids true deletion). Intended to be
 * invoked by a scheduled job once retention periods are configured per evidence type.
 */
public interface EvidenceRetentionService {

    /** Processes up to {@code batchSize} expired, still-active evidence rows. Returns the count processed. */
    int applyRetention(int batchSize);
}
