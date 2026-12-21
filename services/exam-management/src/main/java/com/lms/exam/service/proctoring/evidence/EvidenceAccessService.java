package com.lms.exam.service.proctoring.evidence;

import java.util.UUID;

/**
 * Enforces object-level access control for evidence retrieval and logs every access
 * attempt (granted or denied). Candidate requests are scoped to evidence belonging to
 * that candidate; administrator/proctor access is organisation-scoped and still
 * audited. Role eligibility itself (candidate vs. admin) must already be enforced by
 * the calling controller's {@code @PreAuthorize}.
 */
public interface EvidenceAccessService {

    /**
     * Returns the evidence record if {@code actorId} is authorised to access it,
     * recording the outcome in the audit trail. Throws 404 if the evidence does not
     * exist in {@code organisationId}, or 403 if {@code requireCandidateOwnership} is
     * true and {@code actorId} is not the evidence's candidate.
     */
    EvidenceRecord authorise(UUID organisationId, UUID evidenceId, UUID actorId, boolean requireCandidateOwnership);

    /** Reads and integrity-verifies the stored bytes for an already-authorised record. */
    byte[] readContent(EvidenceRecord record);
}
