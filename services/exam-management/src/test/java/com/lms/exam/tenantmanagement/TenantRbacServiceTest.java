package com.lms.exam.tenantmanagement;

import com.lms.exam.application.ApiException;
import com.lms.exam.tenantmanagement.context.TenantContext;
import com.lms.exam.tenantmanagement.domain.RoleScopeLevel;
import com.lms.exam.tenantmanagement.dto.TenantDtos.CreateCustomRoleRequest;
import com.lms.exam.tenantmanagement.service.TenantRbacService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TenantRbacServiceTest {

    @Mock
    private JdbcTemplate jdbc;

    @Test
    void universityAdminCannotCreatePlatformScopedRole() {
        TenantRbacService service = new TenantRbacService(jdbc);
        TenantContext actor = new TenantContext(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "uni-a", "University A",
                false, Set.of("UNIVERSITY_ADMIN"), Set.of("ROLE_CREATE"));

        CreateCustomRoleRequest req = new CreateCustomRoleRequest(
                "EVIL_PLATFORM_ROLE", "Evil", null, RoleScopeLevel.PLATFORM,
                null, Set.of("PLATFORM_MANAGE"));

        assertThrows(ApiException.class, () -> service.createCustomRole(actor, req));
    }

    @Test
    void universityAdminCannotGrantPlatformPermission() {
        TenantRbacService service = new TenantRbacService(jdbc);
        UUID uniId = UUID.randomUUID();
        TenantContext actor = new TenantContext(
                UUID.randomUUID(), UUID.randomUUID(), uniId, "uni-a", "University A",
                false, Set.of("UNIVERSITY_ADMIN"), Set.of("ROLE_CREATE", "EXAM_CREATE"));

        when(jdbc.queryForList(anyString(), any(Object.class))).thenReturn(List.of(Map.of(
                "id", UUID.randomUUID(),
                "code", "PLATFORM_MANAGE",
                "scope_level", "PLATFORM"
        )));

        CreateCustomRoleRequest req = new CreateCustomRoleRequest(
                "CUSTOM_ADMIN", "Custom Admin", null, RoleScopeLevel.UNIVERSITY,
                uniId, Set.of("PLATFORM_MANAGE"));

        assertThrows(ApiException.class, () -> service.createCustomRole(actor, req));
    }
}
