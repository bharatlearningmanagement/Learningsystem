package com.lms.exam.tenantmanagement.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.exam.application.ApiException;
import com.lms.exam.domain.academic.UniversityType;
import com.lms.exam.tenantmanagement.domain.RoleScopeLevel;
import com.lms.exam.tenantmanagement.domain.SubscriptionPlanCode;
import com.lms.exam.tenantmanagement.domain.TenantStatus;
import com.lms.exam.tenantmanagement.dto.TenantDtos.AssignSubscriptionRequest;
import com.lms.exam.tenantmanagement.dto.TenantDtos.CreateUserAssignmentRequest;
import com.lms.exam.tenantmanagement.dto.TenantDtos.PlatformOverviewResponse;
import com.lms.exam.tenantmanagement.dto.TenantDtos.SecurityAuditResponse;
import com.lms.exam.tenantmanagement.dto.TenantDtos.TenantConfigUpdateRequest;
import com.lms.exam.tenantmanagement.dto.TenantDtos.RegisterTenantRequest;
import com.lms.exam.tenantmanagement.dto.TenantDtos.TenantStatusTransitionRequest;
import com.lms.exam.tenantmanagement.dto.TenantDtos.TenantSummaryResponse;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional
public class TenantManagementService {
    private static final String DEFAULT_PRIMARY_COLOR = "#1E3A5F";
    private static final String DEFAULT_SECONDARY_COLOR = "#0F766E";
    private static final String DEFAULT_ACCENT_COLOR = "#D97706";

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;
    private final SubscriptionService subscriptionService;
    private final UserUniversityAssignmentService assignmentService;

    public TenantManagementService(
            JdbcTemplate jdbc,
            ObjectMapper objectMapper,
            SubscriptionService subscriptionService,
            UserUniversityAssignmentService assignmentService) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
        this.subscriptionService = subscriptionService;
        this.assignmentService = assignmentService;
    }

    public TenantSummaryResponse registerTenant(
            UUID defaultOrganisationId, UUID actorId, UUID correlationId, RegisterTenantRequest request) {
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        String name = request.name().trim();
        UUID universityId = UUID.randomUUID();
        String tenantKey = buildTenantKey(request.tenantKey(), code, universityId);
        String timezone = request.timezone() == null || request.timezone().isBlank() ? "UTC" : request.timezone().trim();
        TenantStatus initialStatus = request.activateImmediately() ? TenantStatus.ACTIVE : TenantStatus.PENDING;

        boolean hasDefault = Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM universities WHERE organisation_id = ? AND is_default = TRUE)",
                Boolean.class, defaultOrganisationId));
        boolean makeDefault = !hasDefault && initialStatus == TenantStatus.ACTIVE;

        try {
            jdbc.update("""
                    INSERT INTO universities (
                        id, organisation_id, tenant_key, code, name, short_name, legal_name,
                        university_type, email, phone, timezone, is_default, status,
                        activated_at, created_by, updated_by
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    universityId, defaultOrganisationId, tenantKey, code, name,
                    trimOrNull(request.shortName()), trimOrNull(request.legalName()),
                    request.universityType().name(), trimOrNull(request.email()), trimOrNull(request.phone()),
                    timezone, makeDefault, initialStatus.name(),
                    initialStatus == TenantStatus.ACTIVE ? Timestamp.from(Instant.now()) : null,
                    actorId, actorId);
        } catch (DuplicateKeyException exception) {
            throw ApiException.conflict("A university tenant with this code or tenant key already exists");
        }

        // Initialize 1:1 branding reusing existing university_branding table
        jdbc.update("""
                INSERT INTO university_branding (
                    university_id, organisation_id, display_title, primary_color, secondary_color,
                    accent_color, document_header_text, support_email, support_phone, updated_by
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                universityId, defaultOrganisationId, name, DEFAULT_PRIMARY_COLOR, DEFAULT_SECONDARY_COLOR,
                DEFAULT_ACCENT_COLOR, name, trimOrNull(request.email()), trimOrNull(request.phone()), actorId);

        // Assign initial subscription plan
        SubscriptionPlanCode plan = request.planCode() == null ? SubscriptionPlanCode.FREE_TRIAL : request.planCode();
        subscriptionService.assignSubscription(
                universityId, defaultOrganisationId, actorId,
                new AssignSubscriptionRequest(plan, plan == SubscriptionPlanCode.FREE_TRIAL ? "TRIAL" : "ACTIVE", null, Map.of()));

        // Optionally assign initial University Admin
        if (request.initialAdminUserId() != null) {
            UUID uniAdminRoleId = jdbc.queryForObject(
                    "SELECT id FROM tenant_roles WHERE code = 'UNIVERSITY_ADMIN' AND university_id IS NULL",
                    UUID.class);
            assignmentService.assignUser(
                    actorId,
                    new CreateUserAssignmentRequest(
                            request.initialAdminUserId(), universityId, true,
                            uniAdminRoleId, RoleScopeLevel.UNIVERSITY, universityId,
                            "Initial university admin on tenant registration"),
                    true);
        }

        writeUniversityAudit(defaultOrganisationId, universityId, actorId, "TENANT_REGISTERED",
                correlationId, Map.of("tenantKey", tenantKey, "status", initialStatus.name(), "plan", plan.name()));

        return getTenant(universityId);
    }

    @Transactional(readOnly = true)
    public List<TenantSummaryResponse> listTenants(TenantStatus status, String query) {
        StringBuilder sql = new StringBuilder("""
                SELECT u.id, u.organisation_id, u.tenant_key, u.code, u.name, u.short_name,
                       u.university_type, u.timezone, u.status, u.is_default,
                       sp.code AS plan_code, us.status AS subscription_status,
                       u.settings_json::text AS settings_json,
                       u.feature_flags_json::text AS feature_flags_json,
                       u.activated_at, u.suspended_at, u.suspension_reason,
                       u.created_at, u.updated_at, u.version
                FROM universities u
                LEFT JOIN university_subscriptions us ON us.university_id = u.id
                LEFT JOIN subscription_plans sp ON sp.id = us.plan_id
                WHERE 1=1
                """);
        List<Object> params = new java.util.ArrayList<>();
        if (status != null) {
            sql.append(" AND u.status = ?");
            params.add(status.name());
        }
        if (query != null && !query.isBlank()) {
            sql.append(" AND (lower(u.name) LIKE ? OR lower(u.code) LIKE ? OR lower(u.tenant_key) LIKE ?)");
            String like = "%" + query.trim().toLowerCase(Locale.ROOT) + "%";
            params.add(like);
            params.add(like);
            params.add(like);
        }
        sql.append(" ORDER BY u.created_at DESC, u.name ASC");
        return jdbc.query(sql.toString(), this::mapTenant, params.toArray());
    }

    @Transactional(readOnly = true)
    public TenantSummaryResponse getTenant(UUID universityId) {
        List<TenantSummaryResponse> rows = jdbc.query("""
                SELECT u.id, u.organisation_id, u.tenant_key, u.code, u.name, u.short_name,
                       u.university_type, u.timezone, u.status, u.is_default,
                       sp.code AS plan_code, us.status AS subscription_status,
                       u.settings_json::text AS settings_json,
                       u.feature_flags_json::text AS feature_flags_json,
                       u.activated_at, u.suspended_at, u.suspension_reason,
                       u.created_at, u.updated_at, u.version
                FROM universities u
                LEFT JOIN university_subscriptions us ON us.university_id = u.id
                LEFT JOIN subscription_plans sp ON sp.id = us.plan_id
                WHERE u.id = ?
                """, this::mapTenant, universityId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("University tenant not found");
        }
        return rows.getFirst();
    }

    public TenantSummaryResponse transitionStatus(
            UUID universityId, UUID actorId, UUID correlationId, TenantStatusTransitionRequest request) {
        TenantSummaryResponse current = getTenant(universityId);
        if (current.version() != request.version()) {
            throw ApiException.conflict("University tenant was modified by another request. Please refresh.");
        }
        TenantStatus target = request.status();
        Timestamp now = Timestamp.from(Instant.now());
        String auditAction = switch (target) {
            case ACTIVE -> "ACTIVATED";
            case SUSPENDED -> "SUSPENDED";
            case DISABLED -> "DISABLED";
            case INACTIVE -> "DEACTIVATED";
            case PENDING -> "UPDATED";
        };

        int updated = jdbc.update("""
                UPDATE universities
                SET status = ?,
                    activated_at = CASE WHEN ? = 'ACTIVE' THEN COALESCE(activated_at, ?) ELSE activated_at END,
                    suspended_at = CASE WHEN ? = 'SUSPENDED' THEN ? ELSE NULL END,
                    suspension_reason = CASE WHEN ? IN ('SUSPENDED', 'DISABLED') THEN ? ELSE NULL END,
                    is_default = CASE WHEN ? <> 'ACTIVE' THEN FALSE ELSE is_default END,
                    updated_by = ?,
                    version = version + 1
                WHERE id = ? AND version = ?
                """,
                target.name(), target.name(), now,
                target.name(), now,
                target.name(), trimOrNull(request.reason()),
                target.name(), actorId, universityId, request.version());

        if (updated == 0) {
            throw ApiException.conflict("Concurrent modification detected while updating tenant status");
        }

        writeUniversityAudit(current.organisationId(), universityId, actorId, auditAction,
                correlationId, Map.of("previousStatus", current.status().name(), "newStatus", target.name(),
                        "reason", request.reason() == null ? "" : request.reason()));

        return getTenant(universityId);
    }

    public TenantSummaryResponse updateConfig(
            UUID universityId, UUID actorId, UUID correlationId, TenantConfigUpdateRequest request) {
        TenantSummaryResponse current = getTenant(universityId);
        if (current.version() != request.version()) {
            throw ApiException.conflict("University tenant was modified by another request. Please refresh.");
        }
        String settingsJson = writeJson(request.settings() == null ? current.settings() : request.settings());
        String featuresJson = writeJson(request.featureFlags() == null ? current.featureFlags() : request.featureFlags());

        jdbc.update("""
                UPDATE universities
                SET settings_json = ?::jsonb,
                    feature_flags_json = ?::jsonb,
                    updated_by = ?,
                    version = version + 1
                WHERE id = ? AND version = ?
                """, settingsJson, featuresJson, actorId, universityId, request.version());

        writeUniversityAudit(current.organisationId(), universityId, actorId, "CONFIG_UPDATED",
                correlationId, Map.of("settingsUpdated", request.settings() != null,
                        "featuresUpdated", request.featureFlags() != null));
        return getTenant(universityId);
    }

    @Transactional(readOnly = true)
    public PlatformOverviewResponse getPlatformOverview() {
        long total = queryCount("SELECT COUNT(*) FROM universities");
        long active = queryCount("SELECT COUNT(*) FROM universities WHERE status = 'ACTIVE'");
        long pending = queryCount("SELECT COUNT(*) FROM universities WHERE status = 'PENDING'");
        long suspended = queryCount("SELECT COUNT(*) FROM universities WHERE status = 'SUSPENDED'");
        long assignments = queryCount("SELECT COUNT(*) FROM user_university_assignments WHERE status = 'ACTIVE'");
        long exams = queryCount("SELECT COUNT(*) FROM examinations WHERE deleted_at IS NULL");
        long students = queryCount("SELECT COUNT(*) FROM student_enrolments WHERE enrolment_status = 'ACTIVE'");

        Map<String, Long> planDist = new LinkedHashMap<>();
        jdbc.query("""
                SELECT sp.code, COUNT(us.id) AS cnt
                FROM subscription_plans sp
                LEFT JOIN university_subscriptions us ON us.plan_id = sp.id
                GROUP BY sp.code
                ORDER BY sp.code
                """, rs -> {
            planDist.put(rs.getString("code"), rs.getLong("cnt"));
        });

        return new PlatformOverviewResponse(total, active, pending, suspended, assignments, exams, students, planDist);
    }

    @Transactional(readOnly = true)
    public List<SecurityAuditResponse> listSecurityAuditLogs(UUID universityId, int limit) {
        int safeLimit = Math.min(Math.max(limit, 1), 200);
        if (universityId != null) {
            return jdbc.query("""
                    SELECT id, actor_id, university_id, organisation_id, event_type,
                           resource_type, resource_id, outcome, reason, correlation_id, occurred_at
                    FROM tenant_security_audit_logs
                    WHERE university_id = ?
                    ORDER BY occurred_at DESC
                    LIMIT ?
                    """, this::mapAudit, universityId, safeLimit);
        }
        return jdbc.query("""
                SELECT id, actor_id, university_id, organisation_id, event_type,
                       resource_type, resource_id, outcome, reason, correlation_id, occurred_at
                FROM tenant_security_audit_logs
                ORDER BY occurred_at DESC
                LIMIT ?
                """, this::mapAudit, safeLimit);
    }

    private long queryCount(String sql) {
        Long value = jdbc.queryForObject(sql, Long.class);
        return value == null ? 0L : value;
    }

    private TenantSummaryResponse mapTenant(ResultSet rs, int rowNum) throws SQLException {
        return new TenantSummaryResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("organisation_id", UUID.class),
                rs.getString("tenant_key"),
                rs.getString("code"),
                rs.getString("name"),
                rs.getString("short_name"),
                UniversityType.valueOf(rs.getString("university_type")),
                rs.getString("timezone"),
                TenantStatus.valueOf(rs.getString("status")),
                rs.getBoolean("is_default"),
                rs.getString("plan_code"),
                rs.getString("subscription_status"),
                readMap(rs.getString("settings_json")),
                readMap(rs.getString("feature_flags_json")),
                toInstant(rs.getTimestamp("activated_at")),
                toInstant(rs.getTimestamp("suspended_at")),
                rs.getString("suspension_reason"),
                toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at")),
                rs.getLong("version")
        );
    }

    private SecurityAuditResponse mapAudit(ResultSet rs, int rowNum) throws SQLException {
        return new SecurityAuditResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("actor_id", UUID.class),
                rs.getObject("university_id", UUID.class),
                rs.getObject("organisation_id", UUID.class),
                rs.getString("event_type"),
                rs.getString("resource_type"),
                rs.getObject("resource_id", UUID.class),
                rs.getString("outcome"),
                rs.getString("reason"),
                rs.getObject("correlation_id", UUID.class),
                toInstant(rs.getTimestamp("occurred_at"))
        );
    }

    private String buildTenantKey(String requestedKey, String code, UUID id) {
        if (requestedKey != null && !requestedKey.isBlank()) {
            return requestedKey.trim().toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9-]+", "-");
        }
        String slug = code.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-");
        return slug + "-" + id.toString().substring(0, 8);
    }

    private void writeUniversityAudit(
            UUID organisationId, UUID universityId, UUID actorId, String action,
            UUID correlationId, Map<String, Object> newValues) {
        jdbc.update("""
                INSERT INTO university_audit_logs (
                    organisation_id, university_id, actor_id, action, new_values, correlation_id
                ) VALUES (?, ?, ?, ?, ?::jsonb, ?)
                """, organisationId, universityId, actorId, action, writeJson(newValues), correlationId);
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

    private String trimOrNull(String value) {
        if (value == null || value.isBlank()) return null;
        return value.trim();
    }

    private Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
