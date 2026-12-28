package com.lms.exam.role.security;

import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/**
 * Default-deny 3-level authorisation evaluator (Role -> Permission -> Scope)
 * and tenant-isolated cache key generator for Redis effective-permission entries.
 */
public final class EffectivePermissionResolver {
    private EffectivePermissionResolver() {
    }

    public record AccessRequest(
            boolean authenticated,
            boolean featureEnabled,
            boolean roleAuthorised,
            String requiredPermission,
            UUID activeUniversityId,
            UUID resourceUniversityId,
            UUID resourceDepartmentId,
            Set<UUID> authorisedDepartmentIds,
            boolean workflowConditionsSatisfied
    ) {}

    /**
     * Default-deny rule:
     * ALLOW ONLY WHEN Authenticated AND Feature Enabled AND Role Authorised
     * AND Permission Granted AND Tenant Scope Valid AND Department Scope Valid
     * AND Workflow Conditions Satisfied.
     */
    public static boolean isAllowed(TenantContext context, AccessRequest request) {
        if (context == null || request == null) return false;
        if (!request.authenticated()) return false;
        if (!request.featureEnabled()) return false;
        if (!request.roleAuthorised()) return false;
        if (!request.workflowConditionsSatisfied()) return false;

        if (request.requiredPermission() == null || request.requiredPermission().isBlank()) {
            return false;
        }
        if (!context.hasPermission(request.requiredPermission())) {
            return false;
        }

        if (!context.platformAdmin()) {
            if (request.activeUniversityId() == null || request.resourceUniversityId() == null) {
                return false;
            }
            if (!Objects.equals(request.activeUniversityId(), request.resourceUniversityId())) {
                return false;
            }
            if (!Objects.equals(context.universityId(), request.resourceUniversityId())) {
                return false;
            }
            if (request.resourceDepartmentId() != null) {
                if (request.authorisedDepartmentIds() == null
                        || !request.authorisedDepartmentIds().contains(request.resourceDepartmentId())) {
                    return false;
                }
            }
        }
        return true;
    }

    /**
     * Generates a tenant-, user-, and version-isolated Redis cache key so stale or
     * cross-tenant effective permissions are never served.
     */
    public static String cacheKey(UUID userId, UUID universityId, long permissionVersion, long scopeVersion) {
        String tenantPart = universityId == null ? "global" : universityId.toString();
        return "emums:perm:v" + permissionVersion + ":s" + scopeVersion + ":t:" + tenantPart + ":u:" + userId;
    }
}
