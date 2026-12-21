package com.lms.exam.service.proctoring.evidence;

import java.time.Instant;
import java.util.Set;
import java.util.UUID;

/**
 * Single entry point for persisting new evidence: validates the file, scans it for
 * malware, hashes and stores the content, and records the metadata row. All
 * proctoring submodules that accept uploads (admit cards, room inspection, incident
 * screenshots, recordings, supervisor uploads) must go through this service rather
 * than writing files or {@code proctoring_evidence} rows themselves.
 */
public interface EvidenceUploadService {

    EvidenceRecord upload(UploadRequest request);

    record UploadRequest(
            UUID organisationId,
            EvidenceType evidenceType,
            UUID examId,
            UUID examAttemptId,
            UUID candidateId,
            UUID uploadedBy,
            String originalFilename,
            byte[] content,
            Set<String> allowedExtensions,
            long maxSizeBytes,
            Instant retentionExpiresAt) {
    }
}
