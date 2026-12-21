package com.sourcecode.exam.auth_service.controller;

import com.sourcecode.exam.auth_service.entity.Department;
import com.sourcecode.exam.auth_service.entity.Role;
import com.sourcecode.exam.auth_service.entity.User;
import com.sourcecode.exam.auth_service.exception.ApiException;
import com.sourcecode.exam.auth_service.repository.UserRepository;
import com.sourcecode.exam.auth_service.security.JwtService;
import com.sourcecode.exam.auth_service.security.SessionService;
import com.sourcecode.exam.auth_service.service.DepartmentService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DepartmentControllerTest {
    private final DepartmentService departments = mock(DepartmentService.class);
    private final UserRepository users = mock(UserRepository.class);
    private final JwtService jwt = mock(JwtService.class);
    private final SessionService sessions = mock(SessionService.class);
    private final UUID organisation = UUID.randomUUID();
    private final UUID id = UUID.randomUUID();
    private final DepartmentController controller = new DepartmentController(
            departments, users, jwt, sessions, organisation);

    private void token(Role role) {
        when(jwt.role("token")).thenReturn(role.name());
        when(jwt.userId("token")).thenReturn(id);
        when(jwt.organisationId("token")).thenReturn(organisation);
        when(jwt.sessionId("token")).thenReturn("session");
        when(users.findByIdAndRoleAndActiveTrue(id, role)).thenReturn(Optional.of(new User()));
        when(sessions.isCurrent(id, "session")).thenReturn(true);
    }

    @Test
    void departmentUserOnlyListsTheirOwnMembershipsAndCannotCreateDepartments() {
        token(Role.DEPARTMENT);
        Department department = Department.create(organisation, UUID.randomUUID(), "Science");
        when(departments.memberships(organisation, id)).thenReturn(List.of(department));
        assertThat(controller.mine("Bearer token")).extracting(DepartmentController.DepartmentResponse::id)
                .containsExactly(department.getId());
        assertThatThrownBy(() -> controller.create(
                new DepartmentController.CreateDepartmentRequest("Other"), "Bearer token"))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void candidateCannotListDepartmentsAndExpiredSessionIsRejected() {
        token(Role.STUDENT);
        assertThatThrownBy(() -> controller.mine("Bearer token"))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        when(sessions.isCurrent(id, "session")).thenReturn(false);
        assertThatThrownBy(() -> controller.mine("Bearer token"))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }

    @Test
    void wrongOrganisationCannotManageDepartments() {
        token(Role.ADMIN);
        when(jwt.organisationId("token")).thenReturn(UUID.randomUUID());
        assertThatThrownBy(() -> controller.list("Bearer token"))
                .isInstanceOfSatisfying(ApiException.class, error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));
    }
}
