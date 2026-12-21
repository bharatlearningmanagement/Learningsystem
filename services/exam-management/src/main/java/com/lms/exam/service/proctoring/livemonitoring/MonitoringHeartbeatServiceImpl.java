package com.lms.exam.service.proctoring.livemonitoring;

import com.lms.exam.application.ApiException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class MonitoringHeartbeatServiceImpl implements MonitoringHeartbeatService {
    private final JdbcTemplate jdbc;
    private final long timeoutSeconds;

    public MonitoringHeartbeatServiceImpl(JdbcTemplate jdbc,
            @Value("${proctoring.heartbeat.timeout:90s}") Duration timeout) {
        if (timeout == null || timeout.compareTo(Duration.ofSeconds(30)) < 0
                || timeout.compareTo(Duration.ofHours(1)) > 0) {
            throw new IllegalArgumentException("Monitoring heartbeat timeout must be between 30 seconds and 1 hour");
        }
        this.jdbc = jdbc;
        this.timeoutSeconds = timeout.toSeconds();
    }

    @Override
    public Session heartbeat(UUID organisationId, UUID candidateId, UUID attemptId) {
        var matches = jdbc.query("""
                SELECT a.status, a.deadline_at > clock_timestamp() AS within_deadline
                FROM exam_attempts a JOIN examinations e ON e.id = a.exam_id
                WHERE a.id = ? AND a.candidate_id = ? AND e.organisation_id = ?
                FOR UPDATE OF a
                """, (rs, row) -> rs.getString("status").equals("IN_PROGRESS")
                        && rs.getBoolean("within_deadline"), attemptId, candidateId, organisationId);
        if (matches.isEmpty()) throw ApiException.notFound("Examination attempt");
        if (!matches.getFirst()) throw ApiException.conflict("Heartbeat requires an active examination attempt");

        var previous = jdbc.query("""
                SELECT id, last_heartbeat_at,
                    last_heartbeat_at <= clock_timestamp() - (? * interval '1 second') AS interrupted
                FROM monitoring_sessions WHERE attempt_id = ?
                """, (rs, row) -> new Previous(rs.getObject("id", UUID.class),
                rs.getTimestamp("last_heartbeat_at").toInstant(), rs.getBoolean("interrupted")),
                timeoutSeconds, attemptId);
        UUID sessionId;
        if (previous.isEmpty()) {
            sessionId = UUID.randomUUID();
            jdbc.update("INSERT INTO monitoring_sessions (id, attempt_id) VALUES (?, ?)", sessionId, attemptId);
        } else {
            Previous last = previous.getFirst();
            sessionId = last.id();
            if (last.interrupted()) {
                jdbc.update("""
                        INSERT INTO monitoring_connection_interruptions (id, session_id, last_heartbeat_at, reconnected_at)
                        VALUES (?, ?, ?, clock_timestamp())
                        """, UUID.randomUUID(), sessionId, java.sql.Timestamp.from(last.lastHeartbeat()));
            }
            jdbc.update("UPDATE monitoring_sessions SET last_heartbeat_at = clock_timestamp() WHERE id = ?", sessionId);
        }
        return find(organisationId, null, sessionId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Session> list(UUID organisationId, UUID examId, int page, int size) {
        validatePage(page, size);
        requireExam(organisationId, examId);
        return jdbc.query(selectSession() + """
                WHERE e.organisation_id = ? AND a.exam_id = ?
                ORDER BY s.last_heartbeat_at DESC, s.id DESC LIMIT ? OFFSET ?
                """, this::mapSession, timeoutSeconds, organisationId, examId, size, (long) page * size);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Interruption> interruptions(UUID organisationId, UUID examId, UUID sessionId, int page, int size) {
        validatePage(page, size);
        find(organisationId, examId, sessionId);
        return jdbc.query("""
                SELECT id, last_heartbeat_at, reconnected_at FROM monitoring_connection_interruptions
                WHERE session_id = ? ORDER BY last_heartbeat_at DESC, id DESC LIMIT ? OFFSET ?
                """, (rs, row) -> new Interruption(rs.getObject("id", UUID.class),
                rs.getTimestamp("last_heartbeat_at").toInstant(), rs.getTimestamp("reconnected_at").toInstant()),
                sessionId, size, (long) page * size);
    }

    private Session find(UUID organisationId, UUID examId, UUID sessionId) {
        var rows = jdbc.query(selectSession() + """
                WHERE e.organisation_id = ? AND s.id = ?
                  AND (CAST(? AS UUID) IS NULL OR a.exam_id = ?)
                """, this::mapSession, timeoutSeconds, organisationId, sessionId, examId, examId);
        if (rows.isEmpty()) throw ApiException.notFound("Monitoring session");
        return rows.getFirst();
    }

    private String selectSession() {
        return """
                SELECT s.id, s.attempt_id, a.candidate_id, s.last_heartbeat_at,
                    CASE WHEN a.status <> 'IN_PROGRESS' OR a.deadline_at <= clock_timestamp() THEN 'ENDED'
                         WHEN s.last_heartbeat_at <= clock_timestamp() - (? * interval '1 second') THEN 'INTERRUPTED'
                         ELSE 'CONNECTED' END AS connection_status
                FROM monitoring_sessions s JOIN exam_attempts a ON a.id = s.attempt_id
                JOIN examinations e ON e.id = a.exam_id
                """;
    }

    private Session mapSession(ResultSet rs, int row) throws SQLException {
        return new Session(rs.getObject("id", UUID.class), rs.getObject("attempt_id", UUID.class),
                rs.getObject("candidate_id", UUID.class), rs.getTimestamp("last_heartbeat_at").toInstant(),
                rs.getString("connection_status"));
    }

    private void requireExam(UUID organisationId, UUID examId) {
        Boolean exists = jdbc.queryForObject("SELECT EXISTS (SELECT 1 FROM examinations WHERE id = ? AND organisation_id = ?)",
                Boolean.class, examId, organisationId);
        if (!Boolean.TRUE.equals(exists)) throw ApiException.notFound("Examination");
    }

    private static void validatePage(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw ApiException.badRequest("page must be >= 0 and size must be from 1 to 100");
        }
    }

    private record Previous(UUID id, Instant lastHeartbeat, boolean interrupted) {}
}
