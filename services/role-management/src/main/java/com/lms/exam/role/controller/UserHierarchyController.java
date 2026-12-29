package com.lms.exam.role.controller;

import com.lms.exam.role.exception.ApiException;
import com.lms.exam.role.security.ActorContext;
import com.lms.exam.role.security.TenantContextHolder;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.util.*;

@RestController
@RequestMapping("/api/v1/role-management/hierarchy")
@PreAuthorize("hasAnyRole('DEPARTMENT', 'DEPARTMENT_ADMIN', 'CONSULTANT', 'TEAMLEADER', 'VENDOR', 'UNIVERSITY_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'ADMIN')")
public class UserHierarchyController {

    private static final Logger log = LoggerFactory.getLogger(UserHierarchyController.class);
    private final JdbcTemplate jdbc;
    private final ActorContext actorContext;
    private final ObjectProvider<StringRedisTemplate> redisProvider;

    public UserHierarchyController(
            JdbcTemplate jdbc,
            ActorContext actorContext,
            ObjectProvider<StringRedisTemplate> redisProvider) {
        this.jdbc = jdbc;
        this.actorContext = actorContext;
        this.redisProvider = redisProvider;
    }

    public record HierarchyChainResponse(
            UUID userId,
            String roleCode,
            UUID universityId,
            UUID organisationId,
            UUID vendorId,
            UUID teamLeaderId,
            UUID consultantId,
            boolean active
    ) {}

    public record RegisterHierarchyRequest(
            @NotNull UUID userId,
            @NotBlank String roleCode,
            String remarks
    ) {}

    public record SetActiveRequest(
            boolean active,
            String remarks
    ) {}

    @GetMapping("/resolve")
    @Operation(summary = "Resolve the caller's server-authoritative admission hierarchy chain (Vendor -> TL -> Consultant -> Org)")
    public HierarchyChainResponse resolveSelf(
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantHeader) {
        UUID userId = actorContext.userId(auth);
        UUID uniId = resolveUniversityId(auth, tenantHeader);
        return resolveForUser(uniId, userId);
    }

    @GetMapping("/children")
    @PreAuthorize("hasAnyRole('DEPARTMENT', 'DEPARTMENT_ADMIN', 'CONSULTANT', 'TEAMLEADER', 'UNIVERSITY_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN')")
    @Operation(summary = "List direct child users managed by the caller within the active university")
    public List<Map<String, Object>> listChildren(
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantHeader) {
        UUID userId = actorContext.userId(auth);
        UUID uniId = resolveUniversityId(auth, tenantHeader);
        String role = primaryRole(auth);
        if ("DEPARTMENT".equals(role) || "DEPARTMENT_ADMIN".equals(role)
                || "UNIVERSITY_ADMIN".equals(role) || "PLATFORM_SUPER_ADMIN".equals(role)
                || "SUPER_ADMIN".equals(role) || "MULTI_UNIVERSITY_ADMIN".equals(role)) {
            return jdbc.queryForList("""
                    SELECT id, university_id, user_id, role_code, parent_user_id, organisation_id, active, created_at
                    FROM role_management.user_hierarchy
                    WHERE university_id = ?
                    ORDER BY created_at ASC
                    """, uniId);
        }
        return jdbc.queryForList("""
                SELECT id, university_id, user_id, role_code, parent_user_id, organisation_id, active, created_at
                FROM role_management.user_hierarchy
                WHERE university_id = ? AND parent_user_id = ?
                ORDER BY created_at ASC
                """, uniId, userId);
    }

    @PostMapping("/register")
    @Transactional
    @PreAuthorize("hasAnyRole('DEPARTMENT', 'DEPARTMENT_ADMIN', 'CONSULTANT', 'TEAMLEADER')")
    @Operation(summary = "Register a direct child in the hierarchy (Dept->Consultant->TL->Vendor); parent/org/university derived server-side")
    public ResponseEntity<HierarchyChainResponse> registerChild(
            @Valid @RequestBody RegisterHierarchyRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantHeader) {
        UUID creatorId = actorContext.userId(auth);
        UUID uniId = resolveUniversityId(auth, tenantHeader);
        String creatorRole = primaryRole(auth);
        String targetRole = req.roleCode().trim().toUpperCase(Locale.ROOT);

        if (creatorId.equals(req.userId())) {
            throw ApiException.forbidden("You cannot assign or change your own hierarchy node");
        }
        String allowedChild = switch (creatorRole) {
            case "DEPARTMENT", "DEPARTMENT_ADMIN" -> "CONSULTANT";
            case "CONSULTANT" -> "TEAMLEADER";
            case "TEAMLEADER" -> "VENDOR";
            default -> throw ApiException.forbidden("Role " + creatorRole + " cannot create admission hierarchy users");
        };
        if (!allowedChild.equals(targetRole)) {
            throw ApiException.forbidden(creatorRole + " may only create " + allowedChild + " users (requested: " + targetRole + ")");
        }

        UUID orgId = "CONSULTANT".equals(targetRole)
                ? UUID.randomUUID()
                : resolveForUser(uniId, creatorId).organisationId();

        Integer existing = jdbc.queryForObject(
                "SELECT COUNT(*) FROM role_management.user_hierarchy WHERE university_id = ? AND user_id = ?",
                Integer.class, uniId, req.userId());
        if (existing != null && existing > 0) {
            throw ApiException.conflict("User is already registered in this university's hierarchy");
        }

        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO role_management.user_hierarchy
                    (id, university_id, user_id, role_code, parent_user_id, organisation_id, active, created_by)
                VALUES (?, ?, ?, ?, ?, ?, TRUE, ?)
                """, id, uniId, req.userId(), targetRole, creatorId, orgId, creatorId);

        jdbc.update("""
                INSERT INTO role_management.user_hierarchy_audit
                    (id, university_id, target_user_id, actor_user_id, actor_role, action, previous_parent, new_parent, previous_active, new_active, remarks)
                VALUES (?, ?, ?, ?, ?, 'REGISTER_CHILD', NULL, ?, NULL, TRUE, ?)
                """, UUID.randomUUID(), uniId, req.userId(), creatorId, creatorRole, creatorId, req.remarks());

        return ResponseEntity.status(HttpStatus.CREATED).body(resolveForUser(uniId, req.userId()));
    }

    @PostMapping("/{targetUserId}/status")
    @Transactional
    @PreAuthorize("hasAnyRole('DEPARTMENT', 'DEPARTMENT_ADMIN')")
    @Operation(summary = "Activate or deactivate a hierarchy user (protects last active Department user)")
    public Map<String, Object> setActive(
            @PathVariable UUID targetUserId,
            @Valid @RequestBody SetActiveRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantHeader) {
        UUID actorId = actorContext.userId(auth);
        UUID uniId = resolveUniversityId(auth, tenantHeader);
        String actorRole = primaryRole(auth);

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT role_code, active, parent_user_id FROM role_management.user_hierarchy WHERE university_id = ? AND user_id = ?",
                uniId, targetUserId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("Hierarchy user not found in active university");
        }
        String targetRole = String.valueOf(rows.get(0).get("role_code"));
        boolean prevActive = Boolean.TRUE.equals(rows.get(0).get("active"));
        UUID prevParent = (UUID) rows.get(0).get("parent_user_id");

        if (!req.active() && ("DEPARTMENT".equals(targetRole) || "DEPARTMENT_ADMIN".equals(targetRole))) {
            Integer activeDept = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM role_management.user_hierarchy
                    WHERE university_id = ? AND active = TRUE AND role_code IN ('DEPARTMENT', 'DEPARTMENT_ADMIN')
                    """, Integer.class, uniId);
            if (activeDept == null || activeDept <= 1) {
                throw ApiException.conflict("Cannot deactivate the last active Department user for this university");
            }
        }
        if (!req.active()) {
            Integer activeChildren = jdbc.queryForObject("""
                    SELECT COUNT(*) FROM role_management.user_hierarchy
                    WHERE university_id = ? AND parent_user_id = ? AND active = TRUE
                    """, Integer.class, uniId, targetUserId);
            if (activeChildren != null && activeChildren > 0) {
                throw ApiException.conflict("Cannot deactivate user with " + activeChildren
                        + " active subordinate user(s). Reassign them first.");
            }
        }

        jdbc.update("""
                UPDATE role_management.user_hierarchy SET active = ?, updated_at = ?
                WHERE university_id = ? AND user_id = ?
                """, req.active(), java.sql.Timestamp.from(Instant.now()), uniId, targetUserId);

        boolean sessionEvicted = false;
        if (!req.active()) {
            StringRedisTemplate redis = redisProvider.getIfAvailable();
            if (redis != null) {
                try {
                    Boolean deleted = redis.delete("session:" + targetUserId);
                    sessionEvicted = Boolean.TRUE.equals(deleted);
                } catch (Exception ex) {
                    log.warn("Could not evict Redis session for deactivated user {} ({})", targetUserId, ex.getMessage());
                }
            }
        }

        jdbc.update("""
                INSERT INTO role_management.user_hierarchy_audit
                    (id, university_id, target_user_id, actor_user_id, actor_role, action, previous_parent, new_parent, previous_active, new_active, remarks)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), uniId, targetUserId, actorId, actorRole,
                req.active() ? "ACTIVATE" : "DEACTIVATE", prevParent, prevParent, prevActive, req.active(), req.remarks());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("userId", targetUserId);
        out.put("active", req.active());
        out.put("universityId", uniId);
        out.put("sessionEvicted", sessionEvicted);
        return out;
    }

    private HierarchyChainResponse resolveForUser(UUID uniId, UUID userId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT user_id, role_code, parent_user_id, organisation_id, active
                FROM role_management.user_hierarchy
                WHERE university_id = ? AND user_id = ?
                """, uniId, userId);
        if (rows.isEmpty()) {
            throw ApiException.notFound("User is not registered in this university's admission hierarchy");
        }
        Map<String, Object> self = rows.get(0);
        String roleCode = String.valueOf(self.get("role_code"));
        UUID orgId = (UUID) self.get("organisation_id");
        boolean active = Boolean.TRUE.equals(self.get("active"));
        UUID parentId = (UUID) self.get("parent_user_id");

        UUID vendorId = null;
        UUID tlId = null;
        UUID consultantId = null;
        if ("VENDOR".equals(roleCode)) {
            vendorId = userId;
            tlId = parentId;
            if (tlId != null) {
                consultantId = jdbc.query(
                        "SELECT parent_user_id FROM role_management.user_hierarchy WHERE university_id = ? AND user_id = ?",
                        rs -> rs.next() ? rs.getObject(1, UUID.class) : null, uniId, tlId);
            }
        } else if ("TEAMLEADER".equals(roleCode)) {
            tlId = userId;
            consultantId = parentId;
        } else if ("CONSULTANT".equals(roleCode)) {
            consultantId = userId;
        }
        return new HierarchyChainResponse(userId, roleCode, uniId, orgId, vendorId, tlId, consultantId, active);
    }

    private UUID resolveUniversityId(JwtAuthenticationToken auth, String tenantHeader) {
        UUID ctx = TenantContextHolder.currentUniversityId();
        if (ctx != null) return ctx;
        String claim = auth.getToken().getClaimAsString("universityId");
        if (claim != null && !claim.isBlank()) return UUID.fromString(claim.trim());
        if (tenantHeader != null && !tenantHeader.isBlank()) return UUID.fromString(tenantHeader.trim());
        throw ApiException.badRequest("Active university context (X-Tenant-Id) is required");
    }

    private String primaryRole(JwtAuthenticationToken auth) {
        String r = auth.getToken().getClaimAsString("role");
        if (r == null || r.isBlank()) {
            throw ApiException.forbidden("Role claim missing from token");
        }
        return r.trim().toUpperCase(Locale.ROOT).replaceFirst("^ROLE_", "");
    }
}
