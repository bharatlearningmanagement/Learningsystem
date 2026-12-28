package com.lms.exam.service.proctoring.evidence;

import com.lms.exam.application.ApiException;
import java.io.IOException;
import com.lms.exam.config.DomainConfigurationProperties;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class EvidenceAccessServiceImpl implements EvidenceAccessService {
    private final JdbcTemplate jdbc;
    private final EvidenceStorageService storage;
    private final EvidenceIntegrityService integrity;
    private final EvidenceAuditService audit;

    public EvidenceAccessServiceImpl(
            JdbcTemplate jdbc, EvidenceStorageService storage, EvidenceIntegrityService integrity,
            EvidenceAuditService audit) {
        this.jdbc = jdbc;
        this.storage = storage;
        this.integrity = integrity;
        this.audit = audit;
    }

    @Override
    public EvidenceRecord authorise(UUID organisationId, UUID evidenceId, UUID actorId, boolean requireCandidateOwnership) {
        List<EvidenceRecord> rows = jdbc.query(
                "SELECT * FROM proctoring_evidence WHERE id = ? AND organisation_id = ? AND status = 'ACTIVE'",
                this::map, evidenceId, organisationId);
        if (rows.isEmpty()) {
            audit.record(organisationId, evidenceId, actorId, "ACCESS_DENIED", Map.of("reason", "not_found"));
            throw ApiException.notFound("Evidence");
        }
        EvidenceRecord record = rows.getFirst();
        if (requireCandidateOwnership && !actorId.equals(record.candidateId())) {
            audit.record(organisationId, evidenceId, actorId, "ACCESS_DENIED", Map.of("reason", "not_owner"));
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorised to access this evidence");
        }
        audit.record(organisationId, evidenceId, actorId, "ACCESS_GRANTED", Map.of());
        return record;
    }

    @Override
    public byte[] readContent(EvidenceRecord record) {
        try (var input = storage.open(record.storageKey())) {
            byte[] content = input.readAllBytes();
            integrity.verify(record.sha256Hash(), content);
            return content;
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to read evidence content", exception);
        }
    }

    private EvidenceRecord map(ResultSet rs, int row) throws SQLException {
        return new EvidenceRecord(
                rs.getObject("id", UUID.class),
                rs.getObject("organisation_id", UUID.class),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.EVIDENCE_TYPE, rs.getString("evidence_type")),
                rs.getObject("exam_id", UUID.class),
                rs.getObject("exam_attempt_id", UUID.class),
                rs.getObject("candidate_id", UUID.class),
                rs.getObject("uploaded_by", UUID.class),
                rs.getString("storage_key"),
                rs.getString("content_type"),
                rs.getString("original_filename"),
                rs.getLong("size_bytes"),
                rs.getString("sha256_hash"),
                rs.getString("status"),
                rs.getTimestamp("retention_expires_at") == null ? null : rs.getTimestamp("retention_expires_at").toInstant(),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("deleted_at") == null ? null : rs.getTimestamp("deleted_at").toInstant(),
                rs.getLong("version"));
    }
}
