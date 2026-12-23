package com.lms.exam.service.proctoring.incidentmanagement;

import com.lms.exam.application.ApiException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class IncidentManagementServiceImpl implements IncidentManagementService {
    private static final Set<String> MANUAL_TYPES = Set.of("MONITORING_ALERT", "MANUAL_REPORT");
    private static final Set<String> DECISIONS = Set.of(
            "UNDER_REVIEW", "NEEDS_MORE_INFORMATION", "ESCALATED",
            "DISMISSED", "CONFIRMED_POLICY_VIOLATION", "RESOLVED");

    private final JdbcTemplate jdbc;

    public IncidentManagementServiceImpl(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public IncidentService.Incident createManualIncident(
            UUID organisationId, UUID attemptId, UUID reporterId, String incidentType, String description) {
        if (!MANUAL_TYPES.contains(incidentType)) {
            throw ApiException.badRequest("incidentType must be MONITORING_ALERT or MANUAL_REPORT");
        }
        String text = requireText(description, "Description");
        Boolean exists = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM exam_attempts a JOIN examinations e ON e.id = a.exam_id
                    WHERE a.id = ? AND e.organisation_id = ?
                )
                """, Boolean.class, attemptId, organisationId);
        if (!Boolean.TRUE.equals(exists)) throw ApiException.notFound("Examination attempt");

        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO monitoring_incidents (
                    id, exam_attempt_id, incident_type, description, reported_by, review_status)
                VALUES (?, ?, ?, ?, ?, 'OPEN')
                """, id, attemptId, incidentType, text, reporterId);
        jdbc.update("""
                INSERT INTO monitoring_incident_history (
                    id, incident_id, actor_id, action, previous_status, new_status, notes)
                VALUES (?, ?, ?, 'CREATED', NULL, 'OPEN', ?)
                """, UUID.randomUUID(), id, reporterId, text);
        return jdbc.queryForObject("""
                SELECT i.*, a.exam_id, a.candidate_id FROM monitoring_incidents i
                JOIN exam_attempts a ON a.id = i.exam_attempt_id WHERE i.id = ?
                """, (rs, row) -> new IncidentService.Incident(
                rs.getObject("id", UUID.class),
                rs.getObject("exam_id", UUID.class),
                rs.getObject("exam_attempt_id", UUID.class),
                rs.getObject("candidate_id", UUID.class),
                rs.getString("incident_type"),
                rs.getString("description"),
                rs.getString("review_status"),
                rs.getTimestamp("created_at").toInstant(),
                rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version")), id);
    }

    @Override
    public IncidentEvidence linkEvidence(
            UUID organisationId, UUID incidentId, UUID evidenceId, UUID recordingId,
            Integer segmentStartMs, Integer segmentEndMs, String caption, UUID actorId) {
        requireIncident(organisationId, incidentId, false);
        Boolean evidenceExists = jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM proctoring_evidence WHERE id = ? AND organisation_id = ? AND status = 'ACTIVE')",
                Boolean.class, evidenceId, organisationId);
        if (!Boolean.TRUE.equals(evidenceExists)) throw ApiException.notFound("Evidence");
        if (segmentStartMs != null && segmentEndMs != null && segmentEndMs < segmentStartMs) {
            throw ApiException.badRequest("segmentEndMs must be >= segmentStartMs");
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO monitoring_incident_evidence (
                    id, incident_id, evidence_id, recording_id, segment_start_ms, segment_end_ms, caption, linked_by)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?)
                """, id, incidentId, evidenceId, recordingId, segmentStartMs, segmentEndMs,
                caption == null ? null : caption.trim(), actorId);
        return jdbc.queryForObject("SELECT * FROM monitoring_incident_evidence WHERE id = ?", this::mapEvidence, id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<IncidentEvidence> listEvidence(UUID organisationId, UUID incidentId) {
        requireIncident(organisationId, incidentId, false);
        return jdbc.query(
                "SELECT * FROM monitoring_incident_evidence WHERE incident_id = ? ORDER BY linked_at",
                this::mapEvidence, incidentId);
    }

    @Override
    public ReviewDecision recordDecision(
            UUID organisationId, UUID examId, UUID incidentId, UUID reviewerId,
            long version, String decision, String policyReference, String evidenceSummary, String rationale) {
        if (!DECISIONS.contains(decision)) {
            throw ApiException.badRequest("Unsupported incident review decision");
        }
        String text = requireText(rationale, "Rationale");
        if ("CONFIRMED_POLICY_VIOLATION".equals(decision)
                && (policyReference == null || policyReference.isBlank())) {
            throw ApiException.badRequest("policyReference is required to confirm a policy violation");
        }
        IncidentRow current = requireIncident(organisationId, incidentId, true);
        if (!current.examId().equals(examId)) throw ApiException.notFound("Incident");
        if (current.candidateId().equals(reviewerId)) {
            throw ApiException.conflict("Candidates cannot review their own incident");
        }
        if (current.version() != version) {
            throw ApiException.conflict("Incident has changed; reload and try again");
        }

        String nextStatus = "ESCALATED".equals(decision) ? "UNDER_REVIEW" : decision;
        jdbc.update("""
                UPDATE monitoring_incidents
                SET review_status = ?, updated_at = clock_timestamp(), version = version + 1
                WHERE id = ?
                """, nextStatus, incidentId);
        jdbc.update("""
                INSERT INTO monitoring_incident_history (
                    id, incident_id, actor_id, action, previous_status, new_status, notes)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), incidentId, reviewerId, decision, current.status(), nextStatus, text);

        UUID decisionId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO monitoring_incident_reviews (
                    id, incident_id, reviewer_id, decision, policy_reference, evidence_summary, rationale)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, decisionId, incidentId, reviewerId, decision,
                trimOptional(policyReference, 500), trimOptional(evidenceSummary, 2000), text);
        return jdbc.queryForObject("SELECT * FROM monitoring_incident_reviews WHERE id = ?", this::mapDecision,
                decisionId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ReviewDecision> listDecisions(UUID organisationId, UUID examId, UUID incidentId) {
        IncidentRow current = requireIncident(organisationId, incidentId, false);
        if (!current.examId().equals(examId)) throw ApiException.notFound("Incident");
        return jdbc.query(
                "SELECT * FROM monitoring_incident_reviews WHERE incident_id = ? ORDER BY decided_at",
                this::mapDecision, incidentId);
    }

    @Override
    public Appeal submitAppeal(UUID organisationId, UUID incidentId, UUID candidateId, String statement) {
        String text = requireText(statement, "Appeal statement");
        IncidentRow current = requireIncident(organisationId, incidentId, true);
        if (!current.candidateId().equals(candidateId)) {
            throw ApiException.notFound("Incident");
        }
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO monitoring_incident_appeals (id, incident_id, candidate_id, statement, status)
                VALUES (?, ?, ?, ?, 'SUBMITTED')
                """, id, incidentId, candidateId, text);
        jdbc.update("""
                INSERT INTO monitoring_incident_history (
                    id, incident_id, actor_id, action, previous_status, new_status, notes)
                VALUES (?, ?, ?, 'APPEAL_SUBMITTED', ?, ?, ?)
                """, UUID.randomUUID(), incidentId, candidateId, current.status(), current.status(), text);
        return jdbc.queryForObject("SELECT * FROM monitoring_incident_appeals WHERE id = ?", this::mapAppeal, id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Appeal> listAppeals(UUID organisationId, UUID incidentId) {
        requireIncident(organisationId, incidentId, false);
        return jdbc.query(
                "SELECT * FROM monitoring_incident_appeals WHERE incident_id = ? ORDER BY submitted_at DESC",
                this::mapAppeal, incidentId);
    }

    private IncidentRow requireIncident(UUID organisationId, UUID incidentId, boolean lock) {
        var rows = jdbc.query("""
                SELECT i.id, a.exam_id, a.candidate_id, i.review_status, i.version
                FROM monitoring_incidents i
                JOIN exam_attempts a ON a.id = i.exam_attempt_id
                JOIN examinations e ON e.id = a.exam_id
                WHERE e.organisation_id = ? AND i.id = ?
                """ + (lock ? " FOR UPDATE OF i" : ""),
                (rs, row) -> new IncidentRow(
                        rs.getObject("id", UUID.class),
                        rs.getObject("exam_id", UUID.class),
                        rs.getObject("candidate_id", UUID.class),
                        rs.getString("review_status"),
                        rs.getLong("version")),
                organisationId, incidentId);
        if (rows.isEmpty()) throw ApiException.notFound("Incident");
        return rows.getFirst();
    }

    private IncidentEvidence mapEvidence(ResultSet rs, int row) throws SQLException {
        return new IncidentEvidence(
                rs.getObject("id", UUID.class),
                rs.getObject("incident_id", UUID.class),
                rs.getObject("evidence_id", UUID.class),
                rs.getObject("recording_id", UUID.class),
                rs.getObject("segment_start_ms") == null ? null : rs.getInt("segment_start_ms"),
                rs.getObject("segment_end_ms") == null ? null : rs.getInt("segment_end_ms"),
                rs.getString("caption"),
                rs.getObject("linked_by", UUID.class),
                rs.getTimestamp("linked_at").toInstant());
    }

    private ReviewDecision mapDecision(ResultSet rs, int row) throws SQLException {
        return new ReviewDecision(
                rs.getObject("id", UUID.class),
                rs.getObject("incident_id", UUID.class),
                rs.getObject("reviewer_id", UUID.class),
                rs.getString("decision"),
                rs.getString("policy_reference"),
                rs.getString("evidence_summary"),
                rs.getString("rationale"),
                rs.getTimestamp("decided_at").toInstant());
    }

    private Appeal mapAppeal(ResultSet rs, int row) throws SQLException {
        return new Appeal(
                rs.getObject("id", UUID.class),
                rs.getObject("incident_id", UUID.class),
                rs.getObject("candidate_id", UUID.class),
                rs.getString("statement"),
                rs.getString("status"),
                rs.getObject("decided_by", UUID.class),
                rs.getString("decision_notes"),
                rs.getTimestamp("submitted_at").toInstant(),
                rs.getTimestamp("decided_at") == null ? null : rs.getTimestamp("decided_at").toInstant());
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank() || value.length() > 2000) {
            throw ApiException.badRequest(name + " must contain between 1 and 2000 characters");
        }
        return value.trim();
    }

    private static String trimOptional(String value, int max) {
        if (value == null || value.isBlank()) return null;
        return value.length() > max ? value.substring(0, max) : value.trim();
    }

    private record IncidentRow(UUID id, UUID examId, UUID candidateId, String status, long version) {}
}
