package com.lms.exam.tenantmanagement;

import com.lms.exam.application.ApiException;
import com.lms.exam.tenantmanagement.context.TenantAccessValidator;
import com.lms.exam.tenantmanagement.context.TenantContext;
import com.lms.exam.tenantmanagement.context.TenantContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TenantAccessValidatorTest {
    private final TenantAccessValidator validator = new TenantAccessValidator();

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void crossTenantResourceAccessIsRejected() {
        UUID uniA = UUID.randomUUID();
        UUID uniB = UUID.randomUUID();
        TenantContextHolder.set(new TenantContext(
                UUID.randomUUID(), UUID.randomUUID(), uniA, "uni-a", "University A",
                false, Set.of("UNIVERSITY_ADMIN"), Set.of("EXAM_CREATE")));

        assertDoesNotThrow(() -> validator.requireUniversityMatch(uniA));
        assertThrows(ApiException.class, () -> validator.requireUniversityMatch(uniB));
    }

    @Test
    void platformAdminBypassesTenantMismatchCheck() {
        TenantContextHolder.set(new TenantContext(
                UUID.randomUUID(), UUID.randomUUID(), null, null, null,
                true, Set.of("PLATFORM_SUPER_ADMIN"), Set.of("PLATFORM_MANAGE")));

        assertDoesNotThrow(() -> validator.requireUniversityMatch(UUID.randomUUID()));
    }

    @Test
    void missingPermissionIsRejected() {
        TenantContextHolder.set(new TenantContext(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "uni-a", "University A",
                false, Set.of("PROCTOR"), Set.of("MONITORING_VIEW")));

        assertDoesNotThrow(() -> validator.requirePermission("MONITORING_VIEW"));
        assertThrows(ApiException.class, () -> validator.requirePermission("EXAM_PUBLISH"));
    }
}
