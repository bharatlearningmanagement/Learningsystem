package com.lms.exam.query;

import com.lms.exam.application.ActorContext;
import com.lms.exam.application.ApiException;
import com.lms.exam.query.model.ExportFormat;
import com.lms.exam.query.model.ExportRequest;
import com.lms.exam.query.model.ExportScope;
import com.lms.exam.query.model.UnifiedQueryResponse;
import com.lms.exam.tenantmanagement.context.TenantAccessValidator;
import com.lms.exam.tenantmanagement.context.TenantContext;
import com.lms.exam.tenantmanagement.context.TenantContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anySet;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ExamUnifiedQueryControllerTenantIsolationTest {

    private final ExamUnifiedQueryEngine engine = mock(ExamUnifiedQueryEngine.class);
    private final ExamUnifiedQueryController controller = new ExamUnifiedQueryController(
            engine, new ActorContext(), new TenantAccessValidator());

    private final UUID orgId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID uniA = UUID.randomUUID();
    private final UUID uniB = UUID.randomUUID();

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void uniAuditQueryAndExportRejectCrossUniversityMismatchWithForbidden() {
        TenantContextHolder.set(new TenantContext(
                userId, orgId, uniA, "uni-a", "University A",
                false, Set.of("UNIVERSITY_ADMIN"), Set.of()));
        JwtAuthenticationToken auth = jwtAuth("UNIVERSITY_ADMIN");
        ExportRequest exportReq = new ExportRequest(ExportFormat.CSV, ExportScope.ALL_FILTERED, null, null, null, false);

        assertThatThrownBy(() -> controller.uniAuditQuery(uniB, null, auth))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> controller.uniAuditExport(uniB, exportReq, auth))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        verify(engine, never()).query(anyString(), any(), anySet(), anyList(), anyList());
        verify(engine, never()).executeExport(anyString(), any(), any(), any(), any(), anyString(), anySet(), anyBoolean(), anyList(), anyList());
    }

    @Test
    void uniAuditQueryAllowsSameUniversityAndPlatformAdmin() {
        UnifiedQueryResponse<java.util.Map<String, Object>> empty =
                UnifiedQueryResponse.of(List.of(), 0L, 0, 20, List.of(), "digest", Instant.now());
        when(engine.query(anyString(), any(), anySet(), anyList(), anyList())).thenReturn(empty);

        TenantContextHolder.set(new TenantContext(
                userId, orgId, uniA, "uni-a", "University A",
                false, Set.of("UNIVERSITY_ADMIN"), Set.of()));
        assertThat(controller.uniAuditQuery(uniA, null, jwtAuth("UNIVERSITY_ADMIN"))).isEqualTo(empty);

        TenantContextHolder.set(new TenantContext(
                userId, orgId, null, null, null,
                true, Set.of("PLATFORM_SUPER_ADMIN"), Set.of()));
        assertThat(controller.uniAuditQuery(uniB, null, jwtAuth("PLATFORM_SUPER_ADMIN"))).isEqualTo(empty);
    }

    private JwtAuthenticationToken jwtAuth(String role) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .subject(userId.toString())
                .claim("organisation_id", orgId.toString())
                .claim("role", role)
                .build();
        return new JwtAuthenticationToken(jwt, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
    }
}
