package com.sourcecode.exam.auth_service.service;

import com.sourcecode.exam.auth_service.entity.CandidateGroup;
import com.sourcecode.exam.auth_service.entity.Role;
import com.sourcecode.exam.auth_service.entity.User;
import com.sourcecode.exam.auth_service.exception.ApiException;
import com.sourcecode.exam.auth_service.exception.ErrorCode;
import com.sourcecode.exam.auth_service.repository.CandidateGroupRepository;
import com.sourcecode.exam.auth_service.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class CandidateGroupService {
    private final CandidateGroupRepository groups;
    private final UserRepository users;

    public CandidateGroupService(CandidateGroupRepository groups, UserRepository users) {
        this.groups = groups;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<CandidateGroup> list(UUID organisationId) {
        return groups.findByOrganisationIdOrderByNameAsc(organisationId);
    }

    public CandidateGroup create(UUID organisationId, UUID actorId, String name) {
        String normalizedName = name.trim();
        if (groups.existsByOrganisationIdAndNameIgnoreCase(organisationId, normalizedName)) {
            throw ApiException.conflict(ErrorCode.DATA_CONFLICT, "A group with this name already exists");
        }
        return groups.save(CandidateGroup.create(organisationId, actorId, normalizedName));
    }

    @Transactional(readOnly = true)
    public List<User> students(UUID organisationId, UUID groupId) {
        CandidateGroup group = findGroup(organisationId, groupId);
        return users.findAllByIdInAndRoleAndActiveTrue(group.getMemberIds(), Role.STUDENT).stream()
                .sorted(java.util.Comparator.comparing(User::getFullName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    public CandidateGroup replaceMembers(UUID organisationId, UUID groupId, List<UUID> candidateIds) {
        CandidateGroup group = findGroup(organisationId, groupId);
        Set<UUID> requestedIds = Set.copyOf(candidateIds);
        List<User> activeStudents = requestedIds.isEmpty()
                ? List.of()
                : users.findAllByIdInAndRoleAndActiveTrue(requestedIds, Role.STUDENT);
        if (activeStudents.size() != requestedIds.size()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED,
                    "Every group member must be an active student");
        }
        group.replaceMembers(requestedIds);
        return group;
    }

    private CandidateGroup findGroup(UUID organisationId, UUID groupId) {
        return groups.findByIdAndOrganisationId(groupId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Candidate group"));
    }
}
