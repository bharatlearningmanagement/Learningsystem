package com.lms.exam.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class WorkflowNotificationService {
    private static final Logger log = LoggerFactory.getLogger(WorkflowNotificationService.class);

    private final JdbcTemplate jdbc;
    private final boolean enabled;
    private final String defaultChannel;

    public WorkflowNotificationService(
            JdbcTemplate jdbc,
            @Value("${emums.notifications.enabled:true}") boolean enabled,
            @Value("${emums.notifications.default-channel:IN_APP}") String defaultChannel) {
        this.jdbc = jdbc;
        this.enabled = enabled;
        this.defaultChannel = defaultChannel;
    }

    public record NotificationView(
            UUID id,
            UUID universityId,
            UUID recipientUserId,
            String recipientRole,
            String eventType,
            String entityType,
            UUID entityId,
            String entityName,
            String title,
            String message,
            String channel,
            String deliveryStatus,
            UUID createdByUserId,
            UUID submittedByUserId,
            UUID actorUserId,
            Instant readAt,
            Instant createdAt) {}

    public void notifyEvent(
            UUID orgId,
            UUID universityId,
            UUID recipientUserId,
            String recipientRole,
            String eventType,
            String entityType,
            UUID entityId,
            String entityName,
            String title,
            String message,
            UUID createdByUserId,
            UUID submittedByUserId,
            UUID actorUserId) {
        if (!enabled) {
            return;
        }
        String channel = ("EMAIL".equalsIgnoreCase(defaultChannel) || "BOTH".equalsIgnoreCase(defaultChannel))
                ? defaultChannel.toUpperCase()
                : "IN_APP";
        String safeTitle = truncate(title, 255);
        String safeMsg = truncate(message, 2000);
        try {
            jdbc.update("""
                    INSERT INTO workflow_notifications (
                        id, organisation_id, university_id, recipient_user_id, recipient_role,
                        event_type, entity_type, entity_id, entity_name, title, message,
                        channel, delivery_status, created_by_user_id, submitted_by_user_id, actor_user_id
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'SENT', ?, ?, ?)
                    """,
                    UUID.randomUUID(), orgId, universityId, recipientUserId, recipientRole,
                    eventType, entityType, entityId, truncate(entityName, 255),
                    safeTitle, safeMsg, channel, createdByUserId, submittedByUserId, actorUserId);
            if ("EMAIL".equals(channel) || "BOTH".equals(channel)) {
                log.info("[WorkflowNotification][EMAIL] event={} entity={}:{} recipient={} role={} title={}",
                        eventType, entityType, entityId, recipientUserId, recipientRole, safeTitle);
            }
        } catch (Exception ex) {
            log.warn("Could not record workflow notification for {}:{} event={}: {}",
                    entityType, entityId, eventType, ex.getMessage());
        }
    }

    public List<NotificationView> listForUser(UUID orgId, UUID userId, String role, boolean unreadOnly) {
        return jdbc.query("""
                SELECT * FROM workflow_notifications
                WHERE organisation_id = ?
                  AND (recipient_user_id = ? OR (recipient_user_id IS NULL AND recipient_role = ?))
                  AND (? = FALSE OR read_at IS NULL)
                ORDER BY created_at DESC
                LIMIT 100
                """, (rs, i) -> {
            Timestamp readAt = rs.getTimestamp("read_at");
            Timestamp createdAt = rs.getTimestamp("created_at");
            return new NotificationView(
                    rs.getObject("id", UUID.class),
                    rs.getObject("university_id", UUID.class),
                    rs.getObject("recipient_user_id", UUID.class),
                    rs.getString("recipient_role"),
                    rs.getString("event_type"),
                    rs.getString("entity_type"),
                    rs.getObject("entity_id", UUID.class),
                    rs.getString("entity_name"),
                    rs.getString("title"),
                    rs.getString("message"),
                    rs.getString("channel"),
                    rs.getString("delivery_status"),
                    rs.getObject("created_by_user_id", UUID.class),
                    rs.getObject("submitted_by_user_id", UUID.class),
                    rs.getObject("actor_user_id", UUID.class),
                    readAt == null ? null : readAt.toInstant(),
                    createdAt == null ? null : createdAt.toInstant());
        }, orgId, userId, role, unreadOnly);
    }

    public int markRead(UUID orgId, UUID notificationId, UUID userId, String role) {
        return jdbc.update("""
                UPDATE workflow_notifications
                SET read_at = CURRENT_TIMESTAMP
                WHERE organisation_id = ? AND id = ?
                  AND (recipient_user_id = ? OR (recipient_user_id IS NULL AND recipient_role = ?))
                  AND read_at IS NULL
                """, orgId, notificationId, userId, role);
    }

    private static String truncate(String value, int max) {
        if (value == null) return null;
        return value.length() > max ? value.substring(0, max) : value;
    }
}
