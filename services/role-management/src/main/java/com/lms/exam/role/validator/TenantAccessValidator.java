package com.lms.exam.role.validator;

import com.lms.exam.role.exception.ApiException;
import com.lms.exam.role.security.TenantContext;
import com.lms.exam.role.security.TenantContextHolder;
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
