package com.lms.exam.service.proctoring.evidence;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EvidenceRetentionServiceImpl implements EvidenceRetentionService {
    /** Sentinel actor id recorded in the audit trail for automated, non-user-initiated actions. */
    private static final UUID SYSTEM_ACTOR = new UUID(0L, 0L);

    private final JdbcTemplate jdbc;
    private final EvidenceStorageService storage;
    private final EvidenceAuditService audit;

    public EvidenceRetentionServiceImpl(JdbcTemplate jdbc, EvidenceStorageService storage, EvidenceAuditService audit) {
        this.jdbc = jdbc;
        this.storage = storage;
        this.audit = audit;
    }

    @Override
    @Transactional
    public int applyRetention(int batchSize) {
        List<ExpiredRow> rows = jdbc.query("""
                SELECT id, organisation_id, storage_key FROM proctoring_evidence
                WHERE status = 'ACTIVE' AND retention_expires_at IS NOT NULL AND retention_expires_at <= now()
                ORDER BY retention_expires_at
                LIMIT ?
                FOR UPDATE SKIP LOCKED
                """,
                (rs, row) -> new ExpiredRow(rs.getObject("id", UUID.class), rs.getObject("organisation_id", UUID.class),
                        rs.getString("storage_key")),
                batchSize);

        for (ExpiredRow row : rows) {
            storage.delete(row.storageKey());
            jdbc.update("UPDATE proctoring_evidence SET status = 'DELETED', deleted_at = now() WHERE id = ?", row.id());
            audit.record(row.organisationId(), row.id(), SYSTEM_ACTOR, "RETENTION_APPLIED", Map.of());
        }
        return rows.size();
    }

    private record ExpiredRow(UUID id, UUID organisationId, String storageKey) {
    }
}
