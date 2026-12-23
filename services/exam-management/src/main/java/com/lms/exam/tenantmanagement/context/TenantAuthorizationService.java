package com.lms.exam.tenantmanagement.context;

import com.lms.exam.tenantmanagement.domain.RoleScopeLevel;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.stereotype.Service;

import java.util.Set;
import java.util.UUID;

@Service("tenantAuth")
public class TenantAuthorizationService {
    private static final Set<String> PLATFORM_ROLES = Set.of(
            "ROLE_PLATFORM_SUPER_ADMIN", "ROLE_SUPER_ADMIN"
    );

    public boolean isPlatformAdmin(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) return false;
        return authentication.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .anyMatch(PLATFORM_ROLES::contains);
    }

    public boolean hasPermission(String permissionCode) {
        return TenantContextHolder.get()
                .map(ctx -> ctx.hasPermission(permissionCode))
                .orElse(false);
    }

    public boolean hasUniversityAccess(UUID universityId) {
        return TenantContextHolder.get()
                .map(ctx -> ctx.platformAdmin() || universityId.equals(ctx.universityId()))
                .orElse(false);
    }

    public boolean canDelegateScope(RoleScopeLevel targetScope) {
        return TenantContextHolder.get().map(ctx -> {
            if (ctx.platformAdmin()) return true;
            if (targetScope == RoleScopeLevel.PLATFORM || targetScope == RoleScopeLevel.MULTI_UNIVERSITY) {
                return false;
            }
            return ctx.hasPermission("ROLE_ASSIGN") || ctx.hasPermission("ROLE_CREATE");
        }).orElse(false);
    }
}
