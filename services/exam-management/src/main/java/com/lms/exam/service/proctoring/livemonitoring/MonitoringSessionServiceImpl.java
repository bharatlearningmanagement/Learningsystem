package com.lms.exam.service.proctoring.livemonitoring;

import com.lms.exam.application.ApiException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@Transactional
public class MonitoringSessionServiceImpl implements MonitoringSessionService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public MonitoringSessionServiceImpl(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Override
    public MonitoringHeartbeatService.Session initializeForAttempt(UUID organisationId, UUID attemptId, UUID actorId) {
        List<UUID> existing = jdbc.query(
                "SELECT id FROM monitoring_sessions WHERE attempt_id = ?",
                (rs, row) -> rs.getObject("id", UUID.class), attemptId);
        UUID sessionId;
        if (existing.isEmpty()) {
            sessionId = UUID.randomUUID();
            jdbc.update("INSERT INTO monitoring_sessions (id, attempt_id) VALUES (?, ?)", sessionId, attemptId);
            recordEvent(organisationId, sessionId, attemptId, "SESSION_INITIALIZED", "INFO",
                    "Monitoring session initialised for exam attempt", Map.of("actorId", String.valueOf(actorId)));
        } else {
            sessionId = existing.getFirst();
            recordEvent(organisationId, sessionId, attemptId, "SESSION_RECONNECTED", "INFO",
                    "Monitoring session resumed for exam attempt", Map.of("actorId", String.valueOf(actorId)));
        }
        return jdbc.queryForObject("""
                SELECT s.id, s.attempt_id, a.candidate_id, s.last_heartbeat_at,
                    CASE WHEN a.status <> 'IN_PROGRESS' OR a.deadline_at <= clock_timestamp() THEN 'ENDED'
                         ELSE 'CONNECTED' END AS connection_status
                FROM monitoring_sessions s JOIN exam_attempts a ON a.id = s.attempt_id
                WHERE s.id = ?
                """,
                (rs, row) -> new MonitoringHeartbeatService.Session(
                        rs.getObject("id", UUID.class),
                        rs.getObject("attempt_id", UUID.class),
                        rs.getObject("candidate_id", UUID.class),
                        rs.getTimestamp("last_heartbeat_at").toInstant(),
                        rs.getString("connection_status")),
                sessionId);
    }

    @Override
    public void stopForAttempt(UUID attemptId, String reason) {
        var rows = jdbc.query("""
                SELECT s.id, e.organisation_id
                FROM monitoring_sessions s
                JOIN exam_attempts a ON a.id = s.attempt_id
                JOIN examinations e ON e.id = a.exam_id
                WHERE s.attempt_id = ?
                """, (rs, row) -> new SessionRef(rs.getObject("id", UUID.class),
                        rs.getObject("organisation_id", UUID.class)), attemptId);
        if (rows.isEmpty()) return;
        SessionRef ref = rows.getFirst();
        String eventType = "EXPIRED".equals(reason) ? "SESSION_EXPIRED" : "SESSION_STOPPED";
        recordEvent(ref.organisationId(), ref.sessionId(), attemptId, eventType, "INFO",
                "Monitoring session ended: " + reason, Map.of("reason", reason));
    }

    @Override
    public void recordEvent(
            UUID organisationId,
            UUID sessionId,
            UUID attemptId,
            String eventType,
            String severity,
            String description,
            Map<String, Object> metadata) {
        String json = "{}";
        if (metadata != null && !metadata.isEmpty()) {
            try {
                json = objectMapper.writeValueAsString(metadata);
            } catch (Exception ignored) {
                json = "{}";
            }
        }
        jdbc.update("""
                INSERT INTO monitoring_events (
                    id, organisation_id, session_id, attempt_id, event_type, severity, description, metadata)
                VALUES (?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb))
                """, UUID.randomUUID(), organisationId, sessionId, attemptId, eventType,
                severity == null ? "INFO" : severity, description, json);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MonitoringEvent> eventsForSession(
            UUID organisationId, UUID examId, UUID sessionId, int page, int size) {
        if (page < 0 || size < 1 || size > 200) {
            throw ApiException.badRequest("Invalid pagination parameters");
        }
        Boolean exists = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM monitoring_sessions s
                    JOIN exam_attempts a ON a.id = s.attempt_id
                    JOIN examinations e ON e.id = a.exam_id
                    WHERE s.id = ? AND a.exam_id = ? AND e.organisation_id = ?
                )
                """, Boolean.class, sessionId, examId, organisationId);
        if (!Boolean.TRUE.equals(exists)) throw ApiException.notFound("Monitoring session");
        return jdbc.query("""
                SELECT id, session_id, attempt_id, event_type, severity, description, metadata::text, occurred_at
                FROM monitoring_events
                WHERE session_id = ?
                ORDER BY occurred_at DESC, id DESC LIMIT ? OFFSET ?
                """, this::mapEvent, sessionId, size, (long) page * size);
    }

    private MonitoringEvent mapEvent(ResultSet rs, int row) throws SQLException {
        return new MonitoringEvent(
                rs.getObject("id", UUID.class),
                rs.getObject("session_id", UUID.class),
                rs.getObject("attempt_id", UUID.class),
                rs.getString("event_type"),
                rs.getString("severity"),
                rs.getString("description"),
                rs.getString("metadata"),
                rs.getTimestamp("occurred_at").toInstant());
    }

    private record SessionRef(UUID sessionId, UUID organisationId) {}
}
