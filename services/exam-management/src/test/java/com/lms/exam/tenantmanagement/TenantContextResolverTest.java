package com.lms.exam.tenantmanagement;

import com.lms.exam.application.ApiException;
import com.lms.exam.tenantmanagement.context.TenantContext;
import com.lms.exam.tenantmanagement.context.TenantContextResolver;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TenantContextResolverTest {

    @Mock
    private JdbcTemplate jdbc;

    private TenantContextResolver resolver;

    private UUID userId;
    private UUID orgId;
    private UUID uniA;
    private UUID uniB;

    @BeforeEach
    void setUp() {
        resolver = new TenantContextResolver(jdbc);
        userId = UUID.randomUUID();
        orgId = UUID.randomUUID();
        uniA = UUID.randomUUID();
        uniB = UUID.randomUUID();
    }

    private JwtAuthenticationToken authWithRole(String role) {
        Jwt jwt = Jwt.withTokenValue("token")
                .header("alg", "HS256")
                .subject(userId.toString())
                .claim("organisation_id", orgId.toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();
        return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }

    @Test
    void unassignedUniversityIsDeniedEvenWithHeader() {
        when(jdbc.queryForList(anyString(), eq(uniA))).thenReturn(List.of(Map.of(
                "id", uniA,
                "organisation_id", orgId,
                "tenant_key", "uni-a",
                "name", "University A",
                "status", "ACTIVE"
        )));
        when(jdbc.queryForList(anyString(), eq(UUID.class), eq(userId), eq(uniA)))
                .thenReturn(List.of());

        assertThrows(ApiException.class, () -> resolver.resolve(authWithRole("UNIVERSITY_ADMIN"), uniA));
    }

    @Test
    void suspendedUniversityIsDeniedForNonPlatformUser() {
        when(jdbc.queryForList(anyString(), eq(uniB))).thenReturn(List.of(Map.of(
                "id", uniB,
                "organisation_id", orgId,
                "tenant_key", "uni-b",
                "name", "University B",
                "status", "SUSPENDED"
        )));

        assertThrows(ApiException.class, () -> resolver.resolve(authWithRole("UNIVERSITY_ADMIN"), uniB));
    }

    @Test
    void switchingUniversitiesResolvesDistinctRolesAndPermissions() {
        UUID assignA = UUID.randomUUID();
        UUID assignB = UUID.randomUUID();

        when(jdbc.queryForList(anyString(), eq(uniA))).thenReturn(List.of(Map.of(
                "id", uniA, "organisation_id", orgId, "tenant_key", "uni-a", "name", "University A", "status", "ACTIVE"
        )));
        when(jdbc.queryForList(anyString(), eq(UUID.class), eq(userId), eq(uniA))).thenReturn(List.of(assignA));
        when(jdbc.queryForList(anyString(), eq(String.class), eq(assignA)))
                .thenReturn(List.of("UNIVERSITY_ADMIN"))
                .thenReturn(List.of("UNIVERSITY_MANAGE", "EXAM_PUBLISH"));

        when(jdbc.queryForList(anyString(), eq(uniB))).thenReturn(List.of(Map.of(
                "id", uniB, "organisation_id", orgId, "tenant_key", "uni-b", "name", "University B", "status", "ACTIVE"
        )));
        when(jdbc.queryForList(anyString(), eq(UUID.class), eq(userId), eq(uniB))).thenReturn(List.of(assignB));
        when(jdbc.queryForList(anyString(), eq(String.class), eq(assignB)))
                .thenReturn(List.of("PROCTOR"))
                .thenReturn(List.of("MONITORING_VIEW"));

        TenantContext ctxA = resolver.resolve(authWithRole("UNIVERSITY_ADMIN"), uniA);
        TenantContext ctxB = resolver.resolve(authWithRole("UNIVERSITY_ADMIN"), uniB);

        assertTrue(ctxA.hasRole("UNIVERSITY_ADMIN"));
        assertTrue(ctxA.hasPermission("EXAM_PUBLISH"));
        assertFalse(ctxA.hasPermission("MONITORING_VIEW"));

        assertTrue(ctxB.hasRole("PROCTOR"));
        assertTrue(ctxB.hasPermission("MONITORING_VIEW"));
        assertFalse(ctxB.hasPermission("EXAM_PUBLISH"));
        assertEquals(uniB, ctxB.universityId());
    }

    @Test
    void platformAdminCanInspectSuspendedUniversity() {
        when(jdbc.queryForList(anyString(), eq(uniB))).thenReturn(List.of(Map.of(
                "id", uniB, "organisation_id", orgId, "tenant_key", "uni-b", "name", "University B", "status", "SUSPENDED"
        )));
        when(jdbc.queryForList(anyString(), eq(String.class))).thenReturn(List.of("PLATFORM_MANAGE", "TENANT_SUSPEND"));

        TenantContext ctx = resolver.resolve(authWithRole("PLATFORM_SUPER_ADMIN"), uniB);

        assertTrue(ctx.platformAdmin());
        assertTrue(ctx.hasPermission("TENANT_SUSPEND"));
    }
}
