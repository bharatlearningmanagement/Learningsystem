package com.lms.exam.role.validator;

import com.lms.exam.role.exception.ApiException;
import com.lms.exam.role.security.TenantContext;
import com.lms.exam.role.security.TenantContextHolder;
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
    void allowsPlatformAdminCrossUniversityAccess() {
        TenantContextHolder.set(new TenantContext(
                UUID.randomUUID(), UUID.randomUUID(), null, null, null,
                true, Set.of("PLATFORM_SUPER_ADMIN"), Set.of("PLATFORM_MANAGE")));

        assertDoesNotThrow(() -> validator.requireUniversityMatch(UUID.randomUUID()));
    }

    @Test
    void deniesTenantAdminCrossUniversityAccess() {
        UUID ownUniversity = UUID.randomUUID();
        UUID otherUniversity = UUID.randomUUID();
        TenantContextHolder.set(new TenantContext(
                UUID.randomUUID(), UUID.randomUUID(), ownUniversity, "uni-a", "Uni A",
                false, Set.of("UNIVERSITY_ADMIN"), Set.of("ROLE_CREATE")));

        assertDoesNotThrow(() -> validator.requireUniversityMatch(ownUniversity));
        assertThrows(ApiException.class, () -> validator.requireUniversityMatch(otherUniversity));
    }

    @Test
    void enforcesRequiredPermission() {
        TenantContextHolder.set(new TenantContext(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "uni-a", "Uni A",
                false, Set.of("DEPARTMENT_ADMIN"), Set.of("DEPARTMENT_UPDATE")));

        assertDoesNotThrow(() -> validator.requirePermission("DEPARTMENT_UPDATE"));
        assertThrows(ApiException.class, () -> validator.requirePermission("ROLE_CREATE"));
    }
}
