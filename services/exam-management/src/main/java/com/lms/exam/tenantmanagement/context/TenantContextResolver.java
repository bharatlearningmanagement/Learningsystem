package com.lms.exam.tenantmanagement.context;

import com.lms.exam.application.ApiException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Component
public class TenantContextResolver {
    private static final Set<String> PLATFORM_ADMIN_ROLES = Set.of(
            "ROLE_PLATFORM_SUPER_ADMIN", "ROLE_SUPER_ADMIN"
    );

    private final JdbcTemplate jdbc;

    public TenantContextResolver(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public TenantContext resolve(JwtAuthenticationToken authentication, UUID requestedUniversityId) {
        UUID userId = parseUuid(authentication.getToken().getSubject(), "subject");
        UUID orgId = parseOptionalUuid(authentication.getToken().getClaimAsString("organisation_id"));

        boolean isPlatformAdmin = authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(PLATFORM_ADMIN_ROLES::contains);

        if (requestedUniversityId == null) {
            Set<String> jwtRoles = extractJwtRoles(authentication);
            Set<String> permissions = isPlatformAdmin ? loadPlatformAdminPermissions() : Set.of();
            return new TenantContext(userId, orgId, null, null, null, isPlatformAdmin, jwtRoles, permissions);
        }

        List<Map<String, Object>> uniRows = jdbc.queryForList("""
                SELECT id, organisation_id, tenant_key, name, status
                FROM universities
                WHERE id = ?
                """, requestedUniversityId);

        if (uniRows.isEmpty()) {
            throw ApiException.notFound("University tenant not found");
        }

        Map<String, Object> uni = uniRows.getFirst();
        UUID uniOrgId = (UUID) uni.get("organisation_id");
        String tenantKey = (String) uni.get("tenant_key");
        String uniName = (String) uni.get("name");
        String uniStatus = (String) uni.get("status");

        if (!isPlatformAdmin && !"ACTIVE".equals(uniStatus)) {
            throw ApiException.forbidden("University tenant is not active (status: " + uniStatus + ")");
        }

        if (isPlatformAdmin) {
            Set<String> roles = new HashSet<>(extractJwtRoles(authentication));
            roles.add("PLATFORM_SUPER_ADMIN");
            Set<String> permissions = loadAllPermissions();
            return new TenantContext(userId, uniOrgId, requestedUniversityId, tenantKey, uniName,
                    true, roles, permissions);
        }

        // Never trust requestedUniversityId without validating active membership in DB.
        List<UUID> assignmentIds = jdbc.queryForList("""
                SELECT id
                FROM user_university_assignments
                WHERE user_id = ? AND university_id = ? AND status = 'ACTIVE'
                """, UUID.class, userId, requestedUniversityId);

        if (assignmentIds.isEmpty()) {
            writeDeniedAudit(userId, requestedUniversityId, uniOrgId,
                    "TENANT_ACCESS_DENIED", "User has no active membership for requested university");
            throw ApiException.forbidden("You do not have an active assignment for this university");
        }

        UUID assignmentId = assignmentIds.getFirst();
        Set<String> roles = new HashSet<>(jdbc.queryForList("""
                SELECT DISTINCT r.code
                FROM user_university_role_assignments ura
                JOIN tenant_roles r ON r.id = ura.role_id
                WHERE ura.assignment_id = ? AND ura.status = 'ACTIVE' AND r.status = 'ACTIVE'
                """, String.class, assignmentId));

        Set<String> permissions = new HashSet<>(jdbc.queryForList("""
                SELECT DISTINCT p.code
                FROM user_university_role_assignments ura
                JOIN tenant_roles r ON r.id = ura.role_id
                JOIN tenant_role_permissions rp ON rp.role_id = r.id
                JOIN tenant_permissions p ON p.id = rp.permission_id
                WHERE ura.assignment_id = ? AND ura.status = 'ACTIVE' AND r.status = 'ACTIVE'
                """, String.class, assignmentId));

        return new TenantContext(userId, uniOrgId, requestedUniversityId, tenantKey, uniName,
                false, roles, permissions);
    }

    private Set<String> extractJwtRoles(JwtAuthenticationToken authentication) {
        Set<String> roles = new HashSet<>();
        for (GrantedAuthority authority : authentication.getAuthorities()) {
            String name = authority.getAuthority();
            if (name != null && name.startsWith("ROLE_")) {
                roles.add(name.substring(5));
            }
        }
        return roles;
    }

    private Set<String> loadPlatformAdminPermissions() {
        return new HashSet<>(jdbc.queryForList("""
                SELECT DISTINCT p.code
                FROM tenant_roles r
                JOIN tenant_role_permissions rp ON rp.role_id = r.id
                JOIN tenant_permissions p ON p.id = rp.permission_id
                WHERE r.code = 'PLATFORM_SUPER_ADMIN' AND r.university_id IS NULL
                """, String.class));
    }

    private Set<String> loadAllPermissions() {
        return new HashSet<>(jdbc.queryForList("SELECT code FROM tenant_permissions", String.class));
    }

    private void writeDeniedAudit(UUID actorId, UUID universityId, UUID orgId, String eventType, String reason) {
        try {
            jdbc.update("""
                    INSERT INTO tenant_security_audit_logs (
                        actor_id, university_id, organisation_id, event_type, outcome, reason
                    ) VALUES (?, ?, ?, ?, 'DENIED', ?)
                    """, actorId, universityId, orgId, eventType, reason);
        } catch (Exception ignored) {
            // Audit failure must never mask access denial.
        }
    }

    private UUID parseUuid(String value, String name) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw ApiException.badRequest("Authenticated " + name + " must be a valid UUID");
        }
    }

    private UUID parseOptionalUuid(String value) {
        if (value == null || value.isBlank()) return null;
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException exception) {
            return null;
        }
    }
}
