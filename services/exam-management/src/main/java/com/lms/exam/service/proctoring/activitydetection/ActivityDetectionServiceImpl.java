package com.lms.exam.service.proctoring.activitydetection;

import com.lms.exam.application.ApiException;
import java.math.BigDecimal;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
@Transactional
public class ActivityDetectionServiceImpl implements ActivityDetectionService {
    private static final UUID SYSTEM_ACTOR = new UUID(0L, 0L);

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final int defaultCooldownSeconds;

    public ActivityDetectionServiceImpl(
            JdbcTemplate jdbc,
            ObjectMapper objectMapper,
            @Value("${proctoring.activity-detection.cooldown-seconds:60}") int defaultCooldownSeconds) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.defaultCooldownSeconds = Math.max(0, defaultCooldownSeconds);
    }

    @Override
    public DetectionResult recordObservation(
            UUID organisationId,
            UUID sessionId,
            UUID attemptId,
            ObservableEventType eventType,
            String providerName,
            BigDecimal confidence,
            BigDecimal thresholdApplied,
            Map<String, Object> metadata) {
        if (eventType == null) throw ApiException.badRequest("eventType is required");
        if (providerName == null || providerName.isBlank()) throw ApiException.badRequest("providerName is required");
        if (confidence != null && (confidence.compareTo(BigDecimal.ZERO) < 0 || confidence.compareTo(BigDecimal.ONE) > 0)) {
            throw ApiException.badRequest("confidence must be between 0 and 1 when provided");
        }
        if (thresholdApplied != null
                && (thresholdApplied.compareTo(BigDecimal.ZERO) < 0 || thresholdApplied.compareTo(BigDecimal.ONE) > 0)) {
            throw ApiException.badRequest("thresholdApplied must be between 0 and 1 when provided");
        }

        Boolean validSession = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM monitoring_sessions s
                    JOIN exam_attempts a ON a.id = s.attempt_id
                    JOIN examinations e ON e.id = a.exam_id
                    WHERE s.id = ? AND s.attempt_id = ? AND e.organisation_id = ?
                )
                """, Boolean.class, sessionId, attemptId, organisationId);
        if (!Boolean.TRUE.equals(validSession)) throw ApiException.notFound("Monitoring session");

        // Alert deduplication: skip forwarding duplicate alert within cooldown window.
        Boolean recentDuplicate = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM activity_detection_results
                    WHERE session_id = ? AND event_type = ? AND forwarded_to_incident = TRUE
                      AND detected_at > clock_timestamp() - (? * interval '1 second')
                )
                """, Boolean.class, sessionId, eventType.name(), defaultCooldownSeconds);

        boolean meetsThreshold = thresholdApplied == null || confidence == null
                || confidence.compareTo(thresholdApplied) >= 0;
        boolean shouldForward = meetsThreshold && !Boolean.TRUE.equals(recentDuplicate);

        UUID incidentId = null;
        if (shouldForward) {
            incidentId = UUID.randomUUID();
            String description = "Observable monitoring event (" + eventType.name()
                    + ") reported by " + providerName.trim()
                    + ". Requires human review; this is not a determination of misconduct.";
            jdbc.update("""
                    INSERT INTO monitoring_incidents (
                        id, exam_attempt_id, incident_type, description, reported_by, review_status)
                    VALUES (?, ?, 'ACTIVITY_DETECTION_ALERT', ?, ?, 'OPEN')
                    """, incidentId, attemptId, description, SYSTEM_ACTOR);
            jdbc.update("""
                    INSERT INTO monitoring_incident_history (
                        id, incident_id, actor_id, action, previous_status, new_status, notes)
                    VALUES (?, ?, ?, 'CREATED', NULL, 'OPEN', ?)
                    """, UUID.randomUUID(), incidentId, SYSTEM_ACTOR, description);
        }

        String metadataJson = toJson(metadata);
        UUID resultId = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO activity_detection_results (
                    id, organisation_id, session_id, attempt_id, event_type, provider_name,
                    confidence, threshold_applied, forwarded_to_incident, incident_id, metadata)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, CAST(? AS jsonb))
                """, resultId, organisationId, sessionId, attemptId, eventType.name(), providerName.trim(),
                confidence, thresholdApplied, shouldForward, incidentId, metadataJson);

        return jdbc.queryForObject("SELECT * FROM activity_detection_results WHERE id = ?", this::map, resultId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<DetectionResult> listByAttempt(UUID organisationId, UUID attemptId, int page, int size) {
        if (page < 0 || size < 1 || size > 200) throw ApiException.badRequest("Invalid pagination parameters");
        return jdbc.query("""
                SELECT id, session_id, attempt_id, event_type, provider_name, confidence, threshold_applied,
                       forwarded_to_incident, incident_id, metadata::text, detected_at
                FROM activity_detection_results
                WHERE organisation_id = ? AND attempt_id = ?
                ORDER BY detected_at DESC, id DESC LIMIT ? OFFSET ?
                """, this::map, organisationId, attemptId, size, (long) page * size);
    }

    private DetectionResult map(ResultSet rs, int row) throws SQLException {
        return new DetectionResult(
                rs.getObject("id", UUID.class),
                rs.getObject("session_id", UUID.class),
                rs.getObject("attempt_id", UUID.class),
                ObservableEventType.valueOf(rs.getString("event_type")),
                rs.getString("provider_name"),
                rs.getBigDecimal("confidence"),
                rs.getBigDecimal("threshold_applied"),
                rs.getBoolean("forwarded_to_incident"),
                rs.getObject("incident_id", UUID.class),
                rs.getString("metadata"),
                rs.getTimestamp("detected_at").toInstant());
    }

    private String toJson(Map<String, Object> metadata) {
        if (metadata == null || metadata.isEmpty()) return "{}";
        try {
            return objectMapper.writeValueAsString(metadata);
        } catch (Exception ignored) {
            return "{}";
        }
    }
}
