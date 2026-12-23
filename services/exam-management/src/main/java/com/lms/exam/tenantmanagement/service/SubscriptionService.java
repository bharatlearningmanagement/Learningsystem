package com.lms.exam.tenantmanagement.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.exam.application.ApiException;
import com.lms.exam.tenantmanagement.dto.TenantDtos.AssignSubscriptionRequest;
import com.lms.exam.tenantmanagement.dto.TenantDtos.SubscriptionPlanResponse;
import com.lms.exam.tenantmanagement.dto.TenantDtos.UniversitySubscriptionResponse;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional
public class SubscriptionService {
    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public SubscriptionService(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public List<SubscriptionPlanResponse> listPlans() {
        return jdbc.query("""
                SELECT id, code, name, description, max_students, max_admins, max_exams,
                       max_concurrent_exams, storage_quota_gb, video_recording_enabled,
                       recording_retention_days, ai_proctoring_enabled, advanced_reporting_enabled, status
                FROM subscription_plans
                ORDER BY max_students ASC
                """, this::mapPlan);
    }

    @Transactional(readOnly = true)
    public UniversitySubscriptionResponse getSubscription(UUID universityId) {
        List<UniversitySubscriptionResponse> rows = jdbc.query("""
                SELECT us.id, us.university_id, us.status, us.starts_at, us.ends_at,
                       us.entitlement_overrides_json::text AS overrides_json,
                       sp.id AS plan_id, sp.code AS plan_code, sp.name AS plan_name,
                       sp.description, sp.max_students, sp.max_admins, sp.max_exams,
                       sp.max_concurrent_exams, sp.storage_quota_gb, sp.video_recording_enabled,
                       sp.recording_retention_days, sp.ai_proctoring_enabled,
                       sp.advanced_reporting_enabled, sp.status AS plan_status
                FROM university_subscriptions us
                JOIN subscription_plans sp ON sp.id = us.plan_id
                WHERE us.university_id = ?
                """, (rs, i) -> {
            SubscriptionPlanResponse plan = new SubscriptionPlanResponse(
                    rs.getObject("plan_id", UUID.class),
                    rs.getString("plan_code"),
                    rs.getString("plan_name"),
                    rs.getString("description"),
                    rs.getInt("max_students"),
                    rs.getInt("max_admins"),
                    rs.getInt("max_exams"),
                    rs.getInt("max_concurrent_exams"),
                    rs.getInt("storage_quota_gb"),
                    rs.getBoolean("video_recording_enabled"),
                    rs.getInt("recording_retention_days"),
                    rs.getBoolean("ai_proctoring_enabled"),
                    rs.getBoolean("advanced_reporting_enabled"),
                    rs.getString("plan_status")
            );
            return new UniversitySubscriptionResponse(
                    rs.getObject("id", UUID.class),
                    rs.getObject("university_id", UUID.class),
                    plan.code(),
                    plan.name(),
                    rs.getString("status"),
                    toInstant(rs.getTimestamp("starts_at")),
                    toInstant(rs.getTimestamp("ends_at")),
                    readMap(rs.getString("overrides_json")),
                    plan
            );
        }, universityId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("No subscription assigned to this university");
        }
        return rows.getFirst();
    }

    public UniversitySubscriptionResponse assignSubscription(
            UUID universityId, UUID organisationId, UUID actorId, AssignSubscriptionRequest request) {
        List<UUID> planIds = jdbc.queryForList(
                "SELECT id FROM subscription_plans WHERE code = ? AND status = 'ACTIVE'",
                UUID.class, request.planCode().name());
        if (planIds.isEmpty()) {
            throw ApiException.notFound("Active subscription plan not found: " + request.planCode());
        }
        UUID planId = planIds.getFirst();
        String status = request.status() == null || request.status().isBlank() ? "ACTIVE" : request.status().trim().toUpperCase();
        String overridesJson = writeJson(request.entitlementOverrides() == null ? Map.of() : request.entitlementOverrides());
        Timestamp endsAt = request.endsAt() == null ? null : Timestamp.from(request.endsAt());

        int updated = jdbc.update("""
                UPDATE university_subscriptions
                SET plan_id = ?, status = ?, ends_at = ?, entitlement_overrides_json = ?::jsonb,
                    assigned_by = ?, version = version + 1
                WHERE university_id = ?
                """, planId, status, endsAt, overridesJson, actorId, universityId);

        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO university_subscriptions (
                        university_id, organisation_id, plan_id, status, ends_at,
                        entitlement_overrides_json, assigned_by
                    ) VALUES (?, ?, ?, ?, ?, ?::jsonb, ?)
                    """, universityId, organisationId, planId, status, endsAt, overridesJson, actorId);
        }

        jdbc.update("""
                INSERT INTO university_audit_logs (
                    organisation_id, university_id, actor_id, action, new_values
                ) VALUES (?, ?, ?, 'SUBSCRIPTION_ASSIGNED', ?::jsonb)
                """, organisationId, universityId, actorId,
                writeJson(Map.of("planCode", request.planCode().name(), "status", status)));

        return getSubscription(universityId);
    }

    private SubscriptionPlanResponse mapPlan(ResultSet rs, int rowNum) throws SQLException {
        return new SubscriptionPlanResponse(
                rs.getObject("id", UUID.class),
                rs.getString("code"),
                rs.getString("name"),
                rs.getString("description"),
                rs.getInt("max_students"),
                rs.getInt("max_admins"),
                rs.getInt("max_exams"),
                rs.getInt("max_concurrent_exams"),
                rs.getInt("storage_quota_gb"),
                rs.getBoolean("video_recording_enabled"),
                rs.getInt("recording_retention_days"),
                rs.getBoolean("ai_proctoring_enabled"),
                rs.getBoolean("advanced_reporting_enabled"),
                rs.getString("status")
        );
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception exception) {
            throw ApiException.badRequest("Invalid JSON payload");
        }
    }

    private Map<String, Object> readMap(String json) {
        if (json == null || json.isBlank()) return Map.of();
        try {
            return objectMapper.readValue(json, new TypeReference<Map<String, Object>>() {
            });
        } catch (Exception exception) {
            return Map.of();
        }
    }

    private Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
