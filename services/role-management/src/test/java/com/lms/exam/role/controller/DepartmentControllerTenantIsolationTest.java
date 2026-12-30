package com.lms.exam.role.controller;

import com.lms.exam.role.domain.AcademicStatus;
import com.lms.exam.role.dto.DepartmentDtos.DepartmentResponse;
import com.lms.exam.role.dto.DepartmentDtos.StatusRequest;
import com.lms.exam.role.dto.DepartmentDtos.UpdateDepartmentRequest;
import com.lms.exam.role.exception.ApiException;
import com.lms.exam.role.query.RoleUnifiedQueryEngine;
import com.lms.exam.role.security.ActorContext;
import com.lms.exam.role.security.TenantContext;
import com.lms.exam.role.security.TenantContextHolder;
import com.lms.exam.role.service.DepartmentService;
import com.lms.exam.role.validator.TenantAccessValidator;
import jakarta.servlet.http.HttpServletRequest;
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
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DepartmentControllerTenantIsolationTest {

    private final DepartmentService service = mock(DepartmentService.class);
    private final RoleUnifiedQueryEngine queryEngine = mock(RoleUnifiedQueryEngine.class);
    private final DepartmentController controller = new DepartmentController(
            service, new ActorContext(), new TenantAccessValidator(), queryEngine);

    private final UUID orgId = UUID.randomUUID();
    private final UUID userId = UUID.randomUUID();
    private final UUID uniA = UUID.randomUUID();
    private final UUID uniB = UUID.randomUUID();
    private final UUID deptId = UUID.randomUUID();

    @AfterEach
    void tearDown() {
        TenantContextHolder.clear();
    }

    @Test
    void updateAndStatusRejectCrossUniversityDepartmentMutationWithForbidden() {
        TenantContextHolder.set(new TenantContext(
                userId, orgId, uniA, "uni-a", "University A",
                false, Set.of("UNIVERSITY_ADMIN"), Set.of("DEPARTMENT_UPDATE")));
        when(service.getDepartment(orgId, deptId)).thenReturn(departmentFor(uniB));

        JwtAuthenticationToken auth = jwtAuth("UNIVERSITY_ADMIN");
        HttpServletRequest req = mock(HttpServletRequest.class);
        UpdateDepartmentRequest updateReq = new UpdateDepartmentRequest(
                0L, "CS", "Computer Science", null, null, null, null, null, null, null, null, null, null, null);
        StatusRequest statusReq = new StatusRequest(0L, AcademicStatus.INACTIVE);

        assertThatThrownBy(() -> controller.updateDepartment(deptId, updateReq, auth, req))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        assertThatThrownBy(() -> controller.departmentStatus(deptId, statusReq, auth, req))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        verify(service, never()).updateDepartment(any(), any(), any(), any(), any());
        verify(service, never()).setDepartmentStatus(any(), any(), any(), any(), anyLong(), any());
    }

    @Test
    void updateAndStatusAllowSameUniversityAndPlatformAdmin() {
        DepartmentResponse deptInA = departmentFor(uniA);
        when(service.getDepartment(orgId, deptId)).thenReturn(deptInA);
        UpdateDepartmentRequest updateReq = new UpdateDepartmentRequest(
                0L, "CS", "Computer Science", null, null, null, null, null, null, null, null, null, null, null);
        StatusRequest statusReq = new StatusRequest(0L, AcademicStatus.INACTIVE);
        when(service.updateDepartment(orgId, deptId, userId, null, updateReq)).thenReturn(deptInA);
        when(service.setDepartmentStatus(orgId, deptId, userId, null, 0L, AcademicStatus.INACTIVE)).thenReturn(deptInA);

        TenantContextHolder.set(new TenantContext(
                userId, orgId, uniA, "uni-a", "University A",
                false, Set.of("UNIVERSITY_ADMIN"), Set.of("DEPARTMENT_UPDATE")));
        HttpServletRequest req = mock(HttpServletRequest.class);
        assertThat(controller.updateDepartment(deptId, updateReq, jwtAuth("UNIVERSITY_ADMIN"), req)).isEqualTo(deptInA);
        assertThat(controller.departmentStatus(deptId, statusReq, jwtAuth("UNIVERSITY_ADMIN"), req)).isEqualTo(deptInA);

        TenantContextHolder.set(new TenantContext(
                userId, orgId, null, null, null,
                true, Set.of("PLATFORM_SUPER_ADMIN"), Set.of("PLATFORM_MANAGE")));
        DepartmentResponse deptInB = departmentFor(uniB);
        when(service.getDepartment(orgId, deptId)).thenReturn(deptInB);
        when(service.updateDepartment(orgId, deptId, userId, null, updateReq)).thenReturn(deptInB);
        assertThat(controller.updateDepartment(deptId, updateReq, jwtAuth("PLATFORM_SUPER_ADMIN"), req)).isEqualTo(deptInB);
    }

    private DepartmentResponse departmentFor(UUID universityId) {
        return new DepartmentResponse(
                deptId, universityId, "University", "CS", "Computer Science", "CS", "ACADEMIC",
                null, null, null, null, null, null, 0, null, null, AcademicStatus.ACTIVE,
                Instant.now(), Instant.now(), 0L);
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
