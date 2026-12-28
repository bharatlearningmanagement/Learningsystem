package com.lms.exam.role.dto;

import com.lms.exam.role.domain.AssignmentStatus;
import com.lms.exam.role.domain.RoleScopeLevel;
import com.lms.exam.role.domain.TenantStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class RbacDtos {
    private RbacDtos() {
    }

    public record CreateUserAssignmentRequest(
            @NotNull UUID userId,
            @NotNull UUID universityId,
            boolean isDefault,
            UUID initialRoleId,
            RoleScopeLevel scopeType,
            UUID scopeRefId,
            @Size(max = 1000) String reason
    ) {
    }

    public record UpdateAssignmentStatusRequest(
            @NotNull AssignmentStatus status,
            @Size(max = 1000) String reason
    ) {
    }

    public record UserUniversityAssignmentResponse(
            UUID id,
            UUID userId,
            UUID universityId,
            UUID organisationId,
            String universityCode,
            String universityName,
            String tenantKey,
            TenantStatus universityStatus,
            AssignmentStatus status,
            boolean isDefault,
            List<AssignedRoleSummary> roles,
            Instant assignedAt,
            Instant suspendedAt,
            Instant revokedAt,
            String reason
    ) {
    }

    public record AssignedRoleSummary(
            UUID assignmentRoleId,
            UUID roleId,
            String roleCode,
            String roleName,
            RoleScopeLevel scopeLevel,
            String scopeType,
            UUID scopeRefId
    ) {
    }

    public record SwitchTenantRequest(@NotNull UUID universityId) {
    }

    public record ActiveTenantContextResponse(
            UUID userId,
            UUID universityId,
            UUID organisationId,
            String tenantKey,
            String universityName,
            boolean platformAdmin,
            Set<String> roles,
            Set<String> permissions
    ) {
    }

    public record PermissionResponse(
            UUID id,
            String code,
            String name,
            String category,
            RoleScopeLevel scopeLevel,
            String description,
            boolean sensitive
    ) {
    }

    public record RoleResponse(
            UUID id,
            String code,
            String name,
            String description,
            RoleScopeLevel scopeLevel,
            UUID universityId,
            boolean systemRole,
            String status,
            Set<String> permissions
    ) {
    }

    public record RoleMasterResponse(
            Long roleId,
            String roleCode,
            String roleName,
            String description,
            String roleType,
            String mappedSystemRole,
            boolean systemRole,
            String status,
            Instant createdAt,
            Instant updatedAt
    ) {
    }

    public record CreateCustomRoleRequest(
            @NotBlank @Size(max = 80) String code,
            @NotBlank @Size(max = 150) String name,
            @Size(max = 500) String description,
            @NotNull RoleScopeLevel scopeLevel,
            UUID universityId,
            @NotNull Set<String> permissionCodes
    ) {
    }

    public record AssignRoleRequest(
            @NotNull UUID assignmentId,
            @NotNull UUID roleId,
            RoleScopeLevel scopeType,
            UUID scopeRefId
    ) {
    }

    public record SecurityAuditResponse(
            UUID id,
            UUID actorId,
            UUID universityId,
            UUID organisationId,
            String eventType,
            String resourceType,
            UUID resourceId,
            String outcome,
            String reason,
            UUID correlationId,
            Instant occurredAt
    ) {
    }
}
