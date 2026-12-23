package com.lms.exam.tenantmanagement.context;

import com.lms.exam.application.ApiException;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class TenantAccessValidator {

    public void requireUniversityMatch(UUID resourceUniversityId) {
        TenantContext context = TenantContextHolder.get().orElse(null);
        if (context == null || context.platformAdmin()) {
            return;
        }
        if (context.universityId() == null) {
            return;
        }
        if (resourceUniversityId == null || !context.universityId().equals(resourceUniversityId)) {
            throw ApiException.forbidden("Cross-tenant access denied for this resource");
        }
    }

    public void requirePermission(String permissionCode) {
        TenantContext context = TenantContextHolder.require();
        if (!context.hasPermission(permissionCode)) {
            throw ApiException.forbidden("Missing required permission: " + permissionCode);
        }
    }

    public void requireUniversityContext() {
        TenantContext context = TenantContextHolder.require();
        if (!context.hasUniversityScope()) {
            throw ApiException.badRequest("An active university tenant context (X-Tenant-Id) is required");
        }
    }
}
