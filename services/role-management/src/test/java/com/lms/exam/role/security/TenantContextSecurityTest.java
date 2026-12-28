package com.lms.exam.role.security;

import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TenantContextSecurityTest {

    @Test
    void revokedPermissionIsNotGranted() {
        TenantContext ctx = new TenantContext(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "uni-a", "Uni A", false,
                Set.of("UNIVERSITY_ADMIN"), Set.of("UNIVERSITY_VIEW"));

        assertTrue(ctx.hasPermission("UNIVERSITY_VIEW"));
        assertFalse(ctx.hasPermission("ROLE_CREATE"));
        assertFalse(ctx.hasPermission("PLATFORM_MANAGE"));
    }

    @Test
    void platformAdminAlwaysHasPermission() {
        TenantContext ctx = new TenantContext(
                UUID.randomUUID(), UUID.randomUUID(), null,
                null, null, true,
                Set.of("PLATFORM_SUPER_ADMIN"), Set.of());

        assertTrue(ctx.hasPermission("PLATFORM_MANAGE"));
        assertTrue(ctx.hasPermission("ROLE_CREATE"));
        assertFalse(ctx.hasUniversityScope());
    }

    @Test
    void universityScopePresentOnlyWhenUniversityIdSet() {
        TenantContext withUni = new TenantContext(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
                "uni-a", "Uni A", false,
                Set.of("DEPARTMENT_ADMIN"), Set.of("DEPARTMENT_UPDATE"));

        assertTrue(withUni.hasUniversityScope());
        assertTrue(withUni.hasRole("DEPARTMENT_ADMIN"));
        assertFalse(withUni.hasRole("PLATFORM_SUPER_ADMIN"));
    }
}
