package com.lms.exam.tenantmanagement.context;

import java.util.Collections;
import java.util.Set;
import java.util.UUID;

public record TenantContext(
        UUID userId,
        UUID organisationId,
        UUID universityId,
        String tenantKey,
        String universityName,
        boolean platformAdmin,
        Set<String> roles,
        Set<String> permissions
) {
    public TenantContext {
        roles = roles == null ? Set.of() : Collections.unmodifiableSet(Set.copyOf(roles));
        permissions = permissions == null ? Set.of() : Collections.unmodifiableSet(Set.copyOf(permissions));
    }

    public boolean hasPermission(String permission) {
        return platformAdmin || permissions.contains(permission);
    }

    public boolean hasRole(String role) {
        return roles.contains(role);
    }

    public boolean hasUniversityScope() {
        return universityId != null;
    }
}
