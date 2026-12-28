package com.lms.exam.role.security;

import com.lms.exam.role.security.EffectivePermissionResolver.AccessRequest;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EffectivePermissionResolverTest {

    private final UUID orgId = UUID.randomUUID();
    private final UUID uniA = UUID.randomUUID();
    private final UUID uniB = UUID.randomUUID();
    private final UUID deptCs = UUID.randomUUID();
    private final UUID deptMath = UUID.randomUUID();

    @Test
    void deniesByDefaultWhenAnyConditionFails() {
        TenantContext ctx = new TenantContext(
                UUID.randomUUID(), orgId, uniA, "uni-a", "Uni A",
                false, Set.of("UNIVERSITY_ADMIN"), Set.of("DEPARTMENT_CREATE"));

        assertFalse(EffectivePermissionResolver.isAllowed(null,
                new AccessRequest(true, true, true, "DEPARTMENT_CREATE", uniA, uniA, null, Set.of(), true)));
        assertFalse(EffectivePermissionResolver.isAllowed(ctx,
                new AccessRequest(false, true, true, "DEPARTMENT_CREATE", uniA, uniA, null, Set.of(), true)));
        assertFalse(EffectivePermissionResolver.isAllowed(ctx,
                new AccessRequest(true, false, true, "DEPARTMENT_CREATE", uniA, uniA, null, Set.of(), true)));
        assertFalse(EffectivePermissionResolver.isAllowed(ctx,
                new AccessRequest(true, true, false, "DEPARTMENT_CREATE", uniA, uniA, null, Set.of(), true)));
        assertFalse(EffectivePermissionResolver.isAllowed(ctx,
                new AccessRequest(true, true, true, "PLATFORM_MANAGE", uniA, uniA, null, Set.of(), true)));
        assertFalse(EffectivePermissionResolver.isAllowed(ctx,
                new AccessRequest(true, true, true, "DEPARTMENT_CREATE", uniA, uniA, null, Set.of(), false)));
    }

    @Test
    void enforcesCrossUniversityAndCrossDepartmentIsolation() {
        TenantContext ctx = new TenantContext(
                UUID.randomUUID(), orgId, uniA, "uni-a", "Uni A",
                false, Set.of("DEPARTMENT_ADMIN"), Set.of("EXAM_CREATE"));

        assertFalse(EffectivePermissionResolver.isAllowed(ctx,
                new AccessRequest(true, true, true, "EXAM_CREATE", uniA, uniB, deptCs, Set.of(deptCs), true)));
        assertFalse(EffectivePermissionResolver.isAllowed(ctx,
                new AccessRequest(true, true, true, "EXAM_CREATE", uniA, uniA, deptMath, Set.of(deptCs), true)));
        assertTrue(EffectivePermissionResolver.isAllowed(ctx,
                new AccessRequest(true, true, true, "EXAM_CREATE", uniA, uniA, deptCs, Set.of(deptCs), true)));
    }

    @Test
    void buildsTenantAndVersionIsolatedRedisCacheKeys() {
        UUID userId = UUID.randomUUID();
        String keyA1 = EffectivePermissionResolver.cacheKey(userId, uniA, 1, 1);
        String keyB1 = EffectivePermissionResolver.cacheKey(userId, uniB, 1, 1);
        String keyA2 = EffectivePermissionResolver.cacheKey(userId, uniA, 2, 1);

        assertNotEquals(keyA1, keyB1);
        assertNotEquals(keyA1, keyA2);
        assertEquals("emums:perm:v1:s1:t:" + uniA + ":u:" + userId, keyA1);
    }
}
