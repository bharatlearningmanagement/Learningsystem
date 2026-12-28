package com.lms.exam.role.service;

import com.lms.exam.role.domain.RoleScopeLevel;
import com.lms.exam.role.dto.RbacDtos.AssignRoleRequest;
import com.lms.exam.role.dto.RbacDtos.CreateCustomRoleRequest;
import com.lms.exam.role.dto.RbacDtos.PermissionResponse;
import com.lms.exam.role.dto.RbacDtos.RoleMasterResponse;
import com.lms.exam.role.dto.RbacDtos.RoleResponse;
import com.lms.exam.role.exception.ApiException;
import com.lms.exam.role.security.TenantContext;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class TenantRbacService {
    private final JdbcTemplate jdbc;

    public TenantRbacService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Transactional(readOnly = true)
    public List<PermissionResponse> listPermissions(boolean includePlatform) {
        String sql = includePlatform
                ? "SELECT id, code, name, category, scope_level, description, is_sensitive FROM tenant_permissions ORDER BY category, code"
                : "SELECT id, code, name, category, scope_level, description, is_sensitive FROM tenant_permissions WHERE scope_level NOT IN ('PLATFORM') ORDER BY category, code";
        return jdbc.query(sql, (rs, i) -> new PermissionResponse(
                rs.getObject("id", UUID.class),
                rs.getString("code"),
                rs.getString("name"),
                rs.getString("category"),
                RoleScopeLevel.valueOf(rs.getString("scope_level")),
                rs.getString("description"),
                rs.getBoolean("is_sensitive")
        ));
    }

    @Transactional(readOnly = true)
    public List<RoleResponse> listRoles(UUID universityId, boolean includePlatform) {
        StringBuilder sql = new StringBuilder("""
                SELECT id, code, name, description, scope_level, university_id, is_system_role, status
                FROM tenant_roles
                WHERE (university_id IS NULL OR university_id = ?)
                """);
        if (!includePlatform) {
            sql.append(" AND scope_level NOT IN ('PLATFORM', 'MULTI_UNIVERSITY')");
        }
        sql.append(" ORDER BY is_system_role DESC, scope_level, code");
        return jdbc.query(sql.toString(), this::mapRole, universityId);
    }

    @Transactional(readOnly = true)
    public List<RoleMasterResponse> listRoleMaster(String status) {
        String sql = """
                SELECT role_id, role_code, role_name, description, role_type,
                       mapped_system_role, is_system_role, status, created_at, updated_at
                FROM roles
                WHERE (CAST(? AS VARCHAR) IS NULL OR status = ?)
                ORDER BY role_id ASC
                """;
        return jdbc.query(sql, (rs, i) -> new RoleMasterResponse(
                rs.getLong("role_id"),
                rs.getString("role_code"),
                rs.getString("role_name"),
                rs.getString("description"),
                rs.getString("role_type"),
                rs.getString("mapped_system_role"),
                rs.getBoolean("is_system_role"),
                rs.getString("status"),
                toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at"))
        ), status, status);
    }

    public RoleResponse createCustomRole(TenantContext actor, CreateCustomRoleRequest request) {
        boolean isPlatform = actor.platformAdmin();

        if (!isPlatform && (request.scopeLevel() == RoleScopeLevel.PLATFORM
                || request.scopeLevel() == RoleScopeLevel.MULTI_UNIVERSITY)) {
            throw ApiException.forbidden("University administrators cannot create PLATFORM or MULTI_UNIVERSITY roles");
        }

        UUID targetUniversityId = request.universityId() != null ? request.universityId() : actor.universityId();
        if (!isPlatform && targetUniversityId == null) {
            throw ApiException.badRequest("Custom roles created by university admins must be scoped to a university");
        }
        if (!isPlatform && !targetUniversityId.equals(actor.universityId())) {
            throw ApiException.forbidden("Cannot create custom roles for another university");
        }

        List<Map<String, Object>> perms = jdbc.queryForList(
                "SELECT id, code, scope_level FROM tenant_permissions WHERE code = ANY(?)",
                (Object) request.permissionCodes().toArray(String[]::new));
        if (perms.size() != request.permissionCodes().size()) {
            throw ApiException.badRequest("One or more permission codes are invalid");
        }
        for (Map<String, Object> perm : perms) {
            String permCode = (String) perm.get("code");
            RoleScopeLevel permScope = RoleScopeLevel.valueOf((String) perm.get("scope_level"));
            if (!isPlatform) {
                if (permScope == RoleScopeLevel.PLATFORM) {
                    throw ApiException.forbidden("Cannot grant platform permission: " + permCode);
                }
                if (!actor.hasPermission(permCode)) {
                    throw ApiException.forbidden("Cannot grant permission you do not hold: " + permCode);
                }
            }
        }

        UUID roleId = UUID.randomUUID();
        String code = request.code().trim().toUpperCase(Locale.ROOT);
        try {
            jdbc.update("""
                    INSERT INTO tenant_roles (
                        id, code, name, description, scope_level, university_id, is_system_role, status, created_by
                    ) VALUES (?, ?, ?, ?, ?, ?, FALSE, 'ACTIVE', ?)
                    """, roleId, code, request.name().trim(), request.description(),
                    request.scopeLevel().name(), targetUniversityId, actor.userId());
        } catch (DuplicateKeyException exception) {
            throw ApiException.conflict("A role with this code already exists in this scope");
        }

        for (Map<String, Object> perm : perms) {
            UUID permId = (UUID) perm.get("id");
            jdbc.update("""
                    INSERT INTO tenant_role_permissions (role_id, permission_id, granted_by)
                    VALUES (?, ?, ?)
                    """, roleId, permId, actor.userId());
        }

        if (targetUniversityId != null) {
            jdbc.update("""
                    INSERT INTO user_university_role_history (
                        user_id, university_id, role_id, action, scope_type, actor_id, notes
                    ) VALUES (?, ?, ?, 'ROLE_CREATED', ?, ?, ?)
                    """, actor.userId(), targetUniversityId, roleId, request.scopeLevel().name(),
                    actor.userId(), "Created custom role " + code);
        }

        return getRole(roleId);
    }

    public void assignRole(TenantContext actor, AssignRoleRequest request) {
        List<Map<String, Object>> assignmentRows = jdbc.queryForList("""
                SELECT user_id, university_id, organisation_id, status
                FROM user_university_assignments WHERE id = ?
                """, request.assignmentId());
        if (assignmentRows.isEmpty()) {
            throw ApiException.notFound("User-university assignment not found");
        }
        Map<String, Object> assignment = assignmentRows.getFirst();
        if (!"ACTIVE".equals(assignment.get("status"))) {
            throw ApiException.badRequest("Cannot assign roles to a non-active university membership");
        }
        UUID userId = (UUID) assignment.get("user_id");
        UUID universityId = (UUID) assignment.get("university_id");
        UUID orgId = (UUID) assignment.get("organisation_id");

        RoleResponse role = getRole(request.roleId());
        if (!actor.platformAdmin()) {
            if (!universityId.equals(actor.universityId())) {
                throw ApiException.forbidden("Cross-tenant role assignment is denied");
            }
            if (role.scopeLevel() == RoleScopeLevel.PLATFORM || role.scopeLevel() == RoleScopeLevel.MULTI_UNIVERSITY) {
                throw ApiException.forbidden("Only platform admins may assign PLATFORM or MULTI_UNIVERSITY roles");
            }
            if (role.universityId() != null && !role.universityId().equals(universityId)) {
                throw ApiException.forbidden("Custom role does not belong to this university");
            }
        }

        RoleScopeLevel scopeType = request.scopeType() == null ? role.scopeLevel() : request.scopeType();
        try {
            jdbc.update("""
                    INSERT INTO user_university_role_assignments (
                        assignment_id, user_id, university_id, organisation_id,
                        role_id, scope_type, scope_ref_id, status, assigned_by
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?)
                    """, request.assignmentId(), userId, universityId, orgId,
                    request.roleId(), scopeType.name(), request.scopeRefId(), actor.userId());
        } catch (DuplicateKeyException exception) {
            throw ApiException.conflict("This role is already actively assigned in the same scope");
        }

        jdbc.update("""
                INSERT INTO user_university_role_history (
                    user_id, university_id, role_id, action, scope_type, scope_ref_id, actor_id
                ) VALUES (?, ?, ?, 'ROLE_ASSIGNED', ?, ?, ?)
                """, userId, universityId, request.roleId(), scopeType.name(), request.scopeRefId(), actor.userId());
    }

    public void revokeRoleAssignment(TenantContext actor, UUID assignmentRoleId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT ura.user_id, ura.university_id, ura.role_id, ura.scope_type, ura.scope_ref_id,
                       r.scope_level
                FROM user_university_role_assignments ura
                JOIN tenant_roles r ON r.id = ura.role_id
                WHERE ura.id = ? AND ura.status = 'ACTIVE'
                """, assignmentRoleId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("Active role assignment not found");
        }
        Map<String, Object> row = rows.getFirst();
        UUID universityId = (UUID) row.get("university_id");
        RoleScopeLevel roleScope = RoleScopeLevel.valueOf((String) row.get("scope_level"));

        if (!actor.platformAdmin()) {
            if (!universityId.equals(actor.universityId())) {
                throw ApiException.forbidden("Cross-tenant role revocation is denied");
            }
            if (roleScope == RoleScopeLevel.PLATFORM || roleScope == RoleScopeLevel.MULTI_UNIVERSITY) {
                throw ApiException.forbidden("Only platform admins may revoke PLATFORM or MULTI_UNIVERSITY roles");
            }
        }

        jdbc.update("""
                UPDATE user_university_role_assignments
                SET status = 'REVOKED', revoked_at = ?, revoked_by = ?
                WHERE id = ?
                """, Timestamp.from(Instant.now()), actor.userId(), assignmentRoleId);

        jdbc.update("""
                INSERT INTO user_university_role_history (
                    user_id, university_id, role_id, action, scope_type, scope_ref_id, actor_id
                ) VALUES (?, ?, ?, 'ROLE_REVOKED', ?, ?, ?)
                """, row.get("user_id"), universityId, row.get("role_id"),
                row.get("scope_type"), row.get("scope_ref_id"), actor.userId());
    }

    @Transactional(readOnly = true)
    public RoleResponse getRole(UUID roleId) {
        List<RoleResponse> rows = jdbc.query("""
                SELECT id, code, name, description, scope_level, university_id, is_system_role, status
                FROM tenant_roles WHERE id = ?
                """, this::mapRole, roleId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("Role not found");
        }
        return rows.getFirst();
    }

    private RoleResponse mapRole(ResultSet rs, int rowNum) throws SQLException {
        UUID roleId = rs.getObject("id", UUID.class);
        Set<String> perms = new HashSet<>(jdbc.queryForList("""
                SELECT p.code
                FROM tenant_role_permissions rp
                JOIN tenant_permissions p ON p.id = rp.permission_id
                WHERE rp.role_id = ?
                """, String.class, roleId));

        return new RoleResponse(
                roleId,
                rs.getString("code"),
                rs.getString("name"),
                rs.getString("description"),
                RoleScopeLevel.valueOf(rs.getString("scope_level")),
                rs.getObject("university_id", UUID.class),
                rs.getBoolean("is_system_role"),
                rs.getString("status"),
                perms
        );
    }

    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
