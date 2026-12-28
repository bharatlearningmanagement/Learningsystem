package com.lms.exam.tenantmanagement.service;


import com.lms.exam.config.DomainConfigurationProperties;
import com.lms.exam.application.ApiException;
import com.lms.exam.tenantmanagement.dto.TenantDtos.AssignedRoleSummary;
import com.lms.exam.tenantmanagement.dto.TenantDtos.CreateUserAssignmentRequest;
import com.lms.exam.tenantmanagement.dto.TenantDtos.UpdateAssignmentStatusRequest;
import com.lms.exam.tenantmanagement.dto.TenantDtos.UserUniversityAssignmentResponse;
import org.springframework.dao.DuplicateKeyException;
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
public class UserUniversityAssignmentService {
    private final JdbcTemplate jdbc;

    public UserUniversityAssignmentService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public UserUniversityAssignmentResponse assignUser(
            UUID actorId, CreateUserAssignmentRequest request, boolean actorIsPlatformAdmin) {
        List<Map<String, Object>> uniRows = jdbc.queryForList(
                "SELECT organisation_id, status FROM universities WHERE id = ?", request.universityId());
        if (uniRows.isEmpty()) {
            throw ApiException.notFound("University tenant not found");
        }
        UUID orgId = (UUID) uniRows.getFirst().get("organisation_id");

        UUID assignmentId = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO user_university_assignments (
                        id, user_id, university_id, organisation_id, status, is_default,
                        assigned_by, reason
                    ) VALUES (?, ?, ?, ?, 'ACTIVE', ?, ?, ?)
                    """,
                    assignmentId, request.userId(), request.universityId(), orgId,
                    request.isDefault(), actorId, request.reason());
        } catch (DuplicateKeyException exception) {
            throw ApiException.conflict("User already has an active or suspended membership for this university");
        }

        if (request.isDefault()) {
            clearOtherDefaults(request.userId(), assignmentId);
        }

        writeHistory(assignmentId, request.userId(), request.universityId(), orgId,
                "ASSIGNED", null, "ACTIVE", actorId, request.reason());

        if (request.initialRoleId() != null) {
            assignRoleInternal(assignmentId, request.userId(), request.universityId(), orgId,
                    request.initialRoleId(),
                    request.scopeType() == null ? "UNIVERSITY" : request.scopeType(),
                    request.scopeRefId(), actorId, actorIsPlatformAdmin);
        }

        return getAssignment(assignmentId);
    }

    public UserUniversityAssignmentResponse updateStatus(
            UUID assignmentId, UUID actorId, UpdateAssignmentStatusRequest request) {
        UserUniversityAssignmentResponse current = getAssignment(assignmentId);
        String target = request.status();
        Timestamp now = Timestamp.from(Instant.now());

        if ("REVOKED".equals(current.status())) {
            throw ApiException.badRequest("Revoked university memberships cannot be reactivated; create a new assignment.");
        }

        jdbc.update("""
                UPDATE user_university_assignments
                SET status = ?,
                    suspended_at = CASE WHEN ? = 'SUSPENDED' THEN ? ELSE NULL END,
                    revoked_at = CASE WHEN ? = 'REVOKED' THEN ? ELSE revoked_at END,
                    revoked_by = CASE WHEN ? = 'REVOKED' THEN ? ELSE revoked_by END,
                    is_default = CASE WHEN ? <> 'ACTIVE' THEN FALSE ELSE is_default END,
                    reason = COALESCE(?, reason),
                    version = version + 1
                WHERE id = ?
                """,
                target,
                target, now,
                target, now,
                target, actorId,
                target,
                request.reason(), assignmentId);

        if ("REVOKED".equals(target)) {
            // Revoking a membership immediately revokes all role assignments under it.
            jdbc.update("""
                    UPDATE user_university_role_assignments
                    SET status = 'REVOKED', revoked_at = ?, revoked_by = ?
                    WHERE assignment_id = ? AND status = 'ACTIVE'
                    """, now, actorId, assignmentId);
        }

        String action = switch (target) {
            case "ACTIVE" -> "ACTIVATED";
            case "SUSPENDED" -> "SUSPENDED";
            case "REVOKED" -> "REVOKED";
            default -> throw ApiException.badRequest("Invalid assignment status: " + target);
        };
        writeHistory(assignmentId, current.userId(), current.universityId(), current.organisationId(),
                action, current.status(), target, actorId, request.reason());

        return getAssignment(assignmentId);
    }

    @Transactional(readOnly = true)
    public List<UserUniversityAssignmentResponse> listForUser(UUID userId, boolean activeOnly) {
        String sql = """
                SELECT a.id, a.user_id, a.university_id, a.organisation_id,
                       u.code AS university_code, u.name AS university_name,
                       u.tenant_key, u.status AS university_status,
                       a.status, a.is_default, a.assigned_at, a.suspended_at,
                       a.revoked_at, a.reason
                FROM user_university_assignments a
                JOIN universities u ON u.id = a.university_id
                WHERE a.user_id = ?
                """ + (activeOnly ? " AND a.status = 'ACTIVE' AND u.status = 'ACTIVE'" : "")
                + " ORDER BY a.is_default DESC, lower(u.name) ASC";
        return jdbc.query(sql, this::mapAssignment, userId);
    }

    @Transactional(readOnly = true)
    public List<UserUniversityAssignmentResponse> listForUniversity(UUID universityId) {
        return jdbc.query("""
                SELECT a.id, a.user_id, a.university_id, a.organisation_id,
                       u.code AS university_code, u.name AS university_name,
                       u.tenant_key, u.status AS university_status,
                       a.status, a.is_default, a.assigned_at, a.suspended_at,
                       a.revoked_at, a.reason
                FROM user_university_assignments a
                JOIN universities u ON u.id = a.university_id
                WHERE a.university_id = ? AND a.status = 'ACTIVE'
                ORDER BY a.created_at DESC
                """, this::mapAssignment, universityId);
    }

    @Transactional(readOnly = true)
    public UserUniversityAssignmentResponse getAssignment(UUID assignmentId) {
        List<UserUniversityAssignmentResponse> rows = jdbc.query("""
                SELECT a.id, a.user_id, a.university_id, a.organisation_id,
                       u.code AS university_code, u.name AS university_name,
                       u.tenant_key, u.status AS university_status,
                       a.status, a.is_default, a.assigned_at, a.suspended_at,
                       a.revoked_at, a.reason
                FROM user_university_assignments a
                JOIN universities u ON u.id = a.university_id
                WHERE a.id = ?
                """, this::mapAssignment, assignmentId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("User-university assignment not found");
        }
        return rows.getFirst();
    }

    private void assignRoleInternal(
            UUID assignmentId, UUID userId, UUID universityId, UUID orgId,
            UUID roleId, String scopeType, UUID scopeRefId, UUID actorId, boolean actorIsPlatformAdmin) {
        List<Map<String, Object>> roleRows = jdbc.queryForList(
                "SELECT scope_level, university_id FROM tenant_roles WHERE id = ? AND status = 'ACTIVE'", roleId);
        if (roleRows.isEmpty()) {
            throw ApiException.notFound("Active role not found");
        }
        String roleScope = DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.ROLE_SCOPE_LEVEL, (String) roleRows.getFirst().get("scope_level"));
        if (!actorIsPlatformAdmin && ("PLATFORM".equals(roleScope) || "MULTI_UNIVERSITY".equals(roleScope))) {
            throw ApiException.forbidden("Only platform administrators may assign platform or multi-university roles");
        }
        jdbc.update("""
                INSERT INTO user_university_role_assignments (
                    assignment_id, user_id, university_id, organisation_id,
                    role_id, scope_type, scope_ref_id, status, assigned_by
                ) VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?)
                """, assignmentId, userId, universityId, orgId, roleId, scopeType, scopeRefId, actorId);
        jdbc.update("""
                INSERT INTO user_university_role_history (
                    user_id, university_id, role_id, action, scope_type, scope_ref_id, actor_id
                ) VALUES (?, ?, ?, 'ROLE_ASSIGNED', ?, ?, ?)
                """, userId, universityId, roleId, scopeType, scopeRefId, actorId);
    }

    private void clearOtherDefaults(UUID userId, UUID keepAssignmentId) {
        jdbc.update("""
                UPDATE user_university_assignments
                SET is_default = FALSE
                WHERE user_id = ? AND id <> ? AND is_default = TRUE
                """, userId, keepAssignmentId);
    }

    private void writeHistory(
            UUID assignmentId, UUID userId, UUID universityId, UUID orgId,
            String action, String previousStatus, String newStatus, UUID actorId, String reason) {
        jdbc.update("""
                INSERT INTO user_university_assignment_history (
                    assignment_id, user_id, university_id, organisation_id,
                    action, previous_status, new_status, actor_id, reason
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, assignmentId, userId, universityId, orgId, action, previousStatus, newStatus, actorId, reason);
    }

    private UserUniversityAssignmentResponse mapAssignment(ResultSet rs, int rowNum) throws SQLException {
        UUID assignmentId = rs.getObject("id", UUID.class);
        List<AssignedRoleSummary> roles = jdbc.query("""
                SELECT ura.id, ura.role_id, r.code, r.name, r.scope_level, ura.scope_type, ura.scope_ref_id
                FROM user_university_role_assignments ura
                JOIN tenant_roles r ON r.id = ura.role_id
                WHERE ura.assignment_id = ? AND ura.status = 'ACTIVE'
                ORDER BY r.code
                """, (rr, i) -> new AssignedRoleSummary(
                rr.getObject("id", UUID.class),
                rr.getObject("role_id", UUID.class),
                rr.getString("code"),
                rr.getString("name"),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.ROLE_SCOPE_LEVEL, rr.getString("scope_level")),
                rr.getString("scope_type"),
                rr.getObject("scope_ref_id", UUID.class)
        ), assignmentId);

        return new UserUniversityAssignmentResponse(
                assignmentId,
                rs.getObject("user_id", UUID.class),
                rs.getObject("university_id", UUID.class),
                rs.getObject("organisation_id", UUID.class),
                rs.getString("university_code"),
                rs.getString("university_name"),
                rs.getString("tenant_key"),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.TENANT_STATUS, rs.getString("university_status")),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.TENANT_ASSIGNMENT_STATUS, rs.getString("status")),
                rs.getBoolean("is_default"),
                roles,
                toInstant(rs.getTimestamp("assigned_at")),
                toInstant(rs.getTimestamp("suspended_at")),
                toInstant(rs.getTimestamp("revoked_at")),
                rs.getString("reason")
        );
    }

    private Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
