package com.sourcecode.exam.auth_service.service;

import com.sourcecode.exam.auth_service.entity.Department;
import com.sourcecode.exam.auth_service.entity.Role;
import com.sourcecode.exam.auth_service.entity.User;
import com.sourcecode.exam.auth_service.exception.ApiException;
import com.sourcecode.exam.auth_service.repository.DepartmentRepository;
import com.sourcecode.exam.auth_service.repository.UserRepository;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DepartmentServiceTest {
    private final DepartmentRepository departments = mock(DepartmentRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final DepartmentService service = new DepartmentService(departments, users);
    private final UUID organisation = UUID.randomUUID();
    private final UUID user = UUID.randomUUID();

    @Test
    void managesActiveDepartmentUsersAndListsAuthorisedMemberships() {
        Department first = Department.create(organisation, UUID.randomUUID(), "First");
        Department second = Department.create(organisation, UUID.randomUUID(), "Second");
        when(departments.findLocked(first.getId(), organisation)).thenReturn(Optional.of(first));
        when(departments.findLocked(second.getId(), organisation)).thenReturn(Optional.of(second));
        when(users.findByIdAndRoleAndActiveTrue(user, Role.DEPARTMENT)).thenReturn(Optional.of(new User()));
        service.addMember(organisation, first.getId(), user);
        service.addMember(organisation, second.getId(), user);
        assertThat(first.getMembers()).containsExactly(user);
        assertThat(second.getMembers()).containsExactly(user);
        when(departments.findMemberships(organisation, user)).thenReturn(List.of(first, second));
        assertThat(service.memberships(organisation, user)).hasSize(2);
        service.removeMember(organisation, first.getId(), user);
        assertThat(first.getMembers()).isEmpty();
    }

    @Test
    void rejectsInactiveUsersAndOtherOrganisationDepartments() {
        Department department = Department.create(organisation, UUID.randomUUID(), "First");
        when(departments.findLocked(department.getId(), organisation)).thenReturn(Optional.of(department));
        assertThatThrownBy(() -> service.addMember(organisation, department.getId(), user))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.addMember(UUID.randomUUID(), department.getId(), user))
                .isInstanceOf(ApiException.class);
        assertThat(department.getMembers()).isEmpty();
    }
}
