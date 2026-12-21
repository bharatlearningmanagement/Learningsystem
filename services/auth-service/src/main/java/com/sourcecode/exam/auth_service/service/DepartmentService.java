package com.sourcecode.exam.auth_service.service;

import com.sourcecode.exam.auth_service.entity.Department;
import com.sourcecode.exam.auth_service.entity.Role;
import com.sourcecode.exam.auth_service.exception.ApiException;
import com.sourcecode.exam.auth_service.exception.ErrorCode;
import com.sourcecode.exam.auth_service.repository.DepartmentRepository;
import com.sourcecode.exam.auth_service.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class DepartmentService {
    private final DepartmentRepository departments;
    private final UserRepository users;

    public DepartmentService(DepartmentRepository departments, UserRepository users) {
        this.departments = departments;
        this.users = users;
    }

    @Transactional(readOnly = true)
    public List<Department> list(UUID organisationId) {
        return departments.findByOrganisationIdOrderByNameAsc(organisationId);
    }

    @Transactional(readOnly = true)
    public List<Department> memberships(UUID organisationId, UUID userId) {
        return departments.findMemberships(organisationId, userId);
    }

    @Transactional(readOnly = true)
    public java.util.Set<UUID> members(UUID organisationId, UUID departmentId) {
        return departments.findByIdAndOrganisationId(departmentId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Department")).getMembers();
    }

    public Department create(UUID organisationId, UUID actorId, String name) {
        String normalized = name.trim();
        if (normalized.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, "Department name is required");
        }
        if (departments.existsByOrganisationIdAndNameIgnoreCase(organisationId, normalized)) {
            throw ApiException.conflict(ErrorCode.DATA_CONFLICT, "Department already exists");
        }
        try {
            return departments.saveAndFlush(Department.create(organisationId, actorId, normalized));
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict(ErrorCode.DATA_CONFLICT, "Department already exists or creator is invalid");
        }
    }

    public void addMember(UUID organisationId, UUID departmentId, UUID userId) {
        Department department = findLocked(organisationId, departmentId);
        if (users.findByIdAndRoleAndActiveTrue(userId, Role.DEPARTMENT).isEmpty()) {
            throw ApiException.notFound("Active department user");
        }
        department.addMember(userId);
    }

    public void removeMember(UUID organisationId, UUID departmentId, UUID userId) {
        findLocked(organisationId, departmentId).removeMember(userId);
    }

    private Department findLocked(UUID organisationId, UUID departmentId) {
        return departments.findLocked(departmentId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Department"));
    }
}
