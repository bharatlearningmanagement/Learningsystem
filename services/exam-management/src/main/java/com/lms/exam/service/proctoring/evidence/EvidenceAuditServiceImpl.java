package com.lms.exam.service.proctoring.evidence;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EvidenceAuditServiceImpl implements EvidenceAuditService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public EvidenceAuditServiceImpl(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Override
    @Transactional(propagation = Propagation.MANDATORY)
    public void record(UUID organisationId, UUID evidenceId, UUID actorId, String action, Map<String, Object> metadata) {
        String json = toJson(metadata);
        jdbc.update("""
                INSERT INTO proctoring_audit_logs (id, organisation_id, evidence_id, actor_id, action, metadata)
                VALUES (?, ?, ?, ?, ?, CAST(? AS JSONB))
                """, UUID.randomUUID(), organisationId, evidenceId, actorId, action, json);
    }

    private String toJson(Map<String, Object> metadata) {
        if (metadata == null || metadata.isEmpty()) return null;
        try {
            return objectMapper.writeValueAsString(metadata);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Unable to serialise audit metadata", exception);
        }
    }
}
