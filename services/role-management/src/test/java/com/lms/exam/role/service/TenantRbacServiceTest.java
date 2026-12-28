package com.lms.exam.role.service;

import com.lms.exam.role.domain.RoleScopeLevel;
import com.lms.exam.role.dto.RbacDtos.CreateCustomRoleRequest;
import com.lms.exam.role.exception.ApiException;
import com.lms.exam.role.security.TenantContext;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;

class TenantRbacServiceTest {

    private final TenantRbacService service = new TenantRbacService(new JdbcTemplate());

    @Test
    void deniesUniversityAdminCreatingPlatformRole() {
        TenantContext actor = new TenantContext(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "uni-a", "Uni A",
                false, Set.of("UNIVERSITY_ADMIN"), Set.of("ROLE_CREATE"));

        CreateCustomRoleRequest request = new CreateCustomRoleRequest(
                "FAKE_PLATFORM", "Fake Platform", "desc",
                RoleScopeLevel.PLATFORM, null, Set.of("PLATFORM_MANAGE"));

        assertThrows(ApiException.class, () -> service.createCustomRole(actor, request));
    }

    @Test
    void deniesUniversityAdminCreatingMultiUniversityRole() {
        TenantContext actor = new TenantContext(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "uni-a", "Uni A",
                false, Set.of("UNIVERSITY_ADMIN"), Set.of("ROLE_CREATE"));

        CreateCustomRoleRequest request = new CreateCustomRoleRequest(
                "MULTI_FAKE", "Multi Fake", "desc",
                RoleScopeLevel.MULTI_UNIVERSITY, null, Set.of("UNIVERSITY_VIEW"));

        assertThrows(ApiException.class, () -> service.createCustomRole(actor, request));
    }

    @Test
    void deniesUniversityAdminCreatingRoleForAnotherUniversity() {
        TenantContext actor = new TenantContext(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "uni-a", "Uni A",
                false, Set.of("UNIVERSITY_ADMIN"), Set.of("ROLE_CREATE"));

        CreateCustomRoleRequest request = new CreateCustomRoleRequest(
                "OTHER_UNI_ROLE", "Other Uni Role", "desc",
                RoleScopeLevel.DEPARTMENT, UUID.randomUUID(), Set.of("UNIVERSITY_VIEW"));

        assertThrows(ApiException.class, () -> service.createCustomRole(actor, request));
    }
}
