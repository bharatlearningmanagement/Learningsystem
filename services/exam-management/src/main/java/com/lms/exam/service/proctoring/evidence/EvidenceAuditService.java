package com.lms.exam.service.proctoring.evidence;

import java.util.Map;
import java.util.UUID;

/**
 * Append-only audit trail for evidence lifecycle events (upload, access granted/denied,
 * retention, deletion). Backed by {@code proctoring_audit_logs}, which rejects updates
 * and deletes at the database level.
 */
public interface EvidenceAuditService {
    void record(UUID organisationId, UUID evidenceId, UUID actorId, String action, Map<String, Object> metadata);
}
