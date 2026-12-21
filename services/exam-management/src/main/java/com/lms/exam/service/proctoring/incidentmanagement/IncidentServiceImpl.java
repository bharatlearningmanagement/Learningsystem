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
public class IncidentServiceImpl implements IncidentService {
    private static final String SELECT_INCIDENT = """
            SELECT i.*, a.exam_id, a.candidate_id FROM monitoring_incidents i
            JOIN exam_attempts a ON a.id = i.exam_attempt_id
            JOIN examinations e ON e.id = a.exam_id
            """;
    private final JdbcTemplate jdbc;

    public IncidentServiceImpl(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Incident report(UUID organisationId, UUID candidateId, UUID attemptId, String description) {
        String text = requireText(description, "Description");
        var matches = jdbc.query("""
                SELECT a.status, a.deadline_at > CURRENT_TIMESTAMP AS within_deadline
                FROM exam_attempts a JOIN examinations e ON e.id = a.exam_id
                WHERE a.id = ? AND a.candidate_id = ? AND e.organisation_id = ?
                FOR UPDATE OF a
                """, (rs, row) -> rs.getString("status").equals("IN_PROGRESS")
                        && rs.getBoolean("within_deadline"), attemptId, candidateId, organisationId);
        if (matches.isEmpty()) throw ApiException.notFound("Examination attempt");
        if (!matches.getFirst()) throw ApiException.conflict("Technical issues can only be reported during an active attempt");
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO monitoring_incidents (id, exam_attempt_id, incident_type, description,
                    reported_by, review_status) VALUES (?, ?, 'CANDIDATE_TECHNICAL_ISSUE', ?, ?, 'OPEN')
                """, id, attemptId, text, candidateId);
        appendHistory(id, candidateId, "CREATED", null, "OPEN", null);
        return find(organisationId, null, id, false);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Incident> list(UUID organisationId, UUID examId, int page, int size) {
        checkPage(page, size);
        requireExam(organisationId, examId);
        return jdbc.query(SELECT_INCIDENT + """
                WHERE e.organisation_id = ? AND a.exam_id = ?
                ORDER BY i.created_at DESC, i.id DESC LIMIT ? OFFSET ?
                """, this::mapIncident, organisationId, examId, size, (long) page * size);
    }

    @Override
    @Transactional(readOnly = true)
    public List<History> history(UUID organisationId, UUID examId, UUID incidentId, int page, int size) {
        checkPage(page, size);
        find(organisationId, examId, incidentId, false);
        return jdbc.query("""
                SELECT * FROM monitoring_incident_history WHERE incident_id = ?
                ORDER BY occurred_at, id LIMIT ? OFFSET ?
                """, (rs, row) -> new History(rs.getObject("id", UUID.class), rs.getObject("actor_id", UUID.class),
                rs.getString("action"), rs.getString("previous_status"), rs.getString("new_status"),
                rs.getString("notes"), rs.getTimestamp("occurred_at").toInstant()),
                incidentId, size, (long) page * size);
    }

    @Override
    public Incident review(UUID organisationId, UUID examId, UUID incidentId, UUID actorId,
            long version, String status, String notes) {
        String text = requireText(notes, "Review notes");
        Incident current = find(organisationId, examId, incidentId, true);
        if (current.candidateId().equals(actorId)) throw ApiException.conflict("Candidates cannot review their own incident");
        if (current.version() != version) throw ApiException.conflict("Incident has changed; reload and try again");
        boolean allowed = switch (current.status()) {
            case "OPEN", "NEEDS_MORE_INFORMATION" -> "UNDER_REVIEW".equals(status);
            case "UNDER_REVIEW" -> Set.of("NEEDS_MORE_INFORMATION", "DISMISSED", "RESOLVED").contains(status);
            default -> false;
        };
        if (!allowed) throw ApiException.conflict("This incident status transition is not permitted");
        jdbc.update("""
                UPDATE monitoring_incidents SET review_status = ?, updated_at = CURRENT_TIMESTAMP,
                    version = version + 1 WHERE id = ?
                """, status, incidentId);
        appendHistory(incidentId, actorId, status, current.status(), status, text);
        return find(organisationId, examId, incidentId, false);
    }

    private Incident find(UUID organisationId, UUID examId, UUID incidentId, boolean lock) {
        var results = jdbc.query(SELECT_INCIDENT + """
                WHERE e.organisation_id = ? AND i.id = ?
                AND (CAST(? AS UUID) IS NULL OR a.exam_id = ?)
                """ + (lock ? " FOR UPDATE OF i" : ""),
                this::mapIncident, organisationId, incidentId, examId, examId);
        if (results.isEmpty()) throw ApiException.notFound("Incident");
        return results.getFirst();
    }

    private void requireExam(UUID organisationId, UUID examId) {
        Boolean exists = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM examinations WHERE id = ? AND organisation_id = ?)",
                Boolean.class, examId, organisationId);
        if (!Boolean.TRUE.equals(exists)) throw ApiException.notFound("Examination");
    }

    private void appendHistory(UUID incidentId, UUID actorId, String action,
            String previousStatus, String newStatus, String notes) {
        jdbc.update("""
                INSERT INTO monitoring_incident_history
                    (id, incident_id, actor_id, action, previous_status, new_status, notes)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), incidentId, actorId, action, previousStatus, newStatus, notes);
    }

    private Incident mapIncident(ResultSet rs, int row) throws SQLException {
        return new Incident(rs.getObject("id", UUID.class), rs.getObject("exam_id", UUID.class),
                rs.getObject("exam_attempt_id", UUID.class), rs.getObject("candidate_id", UUID.class),
                rs.getString("incident_type"), rs.getString("description"), rs.getString("review_status"),
                rs.getTimestamp("created_at").toInstant(), rs.getTimestamp("updated_at").toInstant(),
                rs.getLong("version"));
    }

    private static String requireText(String value, String name) {
        if (value == null || value.isBlank() || value.length() > 2000) {
            throw ApiException.badRequest(name + " must contain between 1 and 2000 characters");
        }
        return value.trim();
    }

    private static void checkPage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw ApiException.badRequest("page must be >= 0 and size must be from 1 to 100");
        }
    }
}
