package com.lms.exam.auth.service;

import com.lms.exam.auth.entity.CandidateGroup;
import com.lms.exam.auth.entity.Role;
import com.lms.exam.auth.entity.User;
import com.lms.exam.auth.exception.ApiException;
import com.lms.exam.auth.repository.CandidateGroupRepository;
import com.lms.exam.auth.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CandidateGroupServiceTest {
    private final CandidateGroupRepository groups = mock(CandidateGroupRepository.class);
    private final UserRepository users = mock(UserRepository.class);
    private final CandidateGroupService service = new CandidateGroupService(groups, users);
    private final UUID organisationId = UUID.randomUUID();
    private final UUID groupId = UUID.randomUUID();
    private final UUID candidateId = UUID.randomUUID();
    private CandidateGroup group;

    @BeforeEach
    void setUp() {
        group = CandidateGroup.create(organisationId, UUID.randomUUID(), "Cohort A");
        when(groups.findByIdAndOrganisationId(groupId, organisationId)).thenReturn(Optional.of(group));
    }

    @Test
    void replacingMembersAcceptsOnlyActiveStudentAccounts() {
        User student = new User();
        student.setRole(Role.STUDENT);
        student.setActive(true);
        when(users.findAllByIdInAndRoleAndActiveTrue(Set.of(candidateId), Role.STUDENT))
                .thenReturn(List.of(student));

        CandidateGroup updated = service.replaceMembers(organisationId, groupId, List.of(candidateId));

        assertThat(updated.getMemberIds()).containsExactly(candidateId);
    }

    @Test
    void replacingMembersRejectsUnknownInactiveOrNonStudentAccounts() {
        when(users.findAllByIdInAndRoleAndActiveTrue(Set.of(candidateId), Role.STUDENT))
                .thenReturn(List.of());

        assertThatThrownBy(() -> service.replaceMembers(organisationId, groupId, List.of(candidateId)))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("active student");
        assertThat(group.getMemberIds()).isEmpty();
    }

    @Test
    void groupLookupIsOrganisationScoped() {
        when(groups.findByIdAndOrganisationId(groupId, organisationId)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.students(organisationId, groupId))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("Candidate group");
    }
}
