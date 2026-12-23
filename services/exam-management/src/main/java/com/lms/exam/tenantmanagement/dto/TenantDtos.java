package com.lms.exam.tenantmanagement.dto;

import com.lms.exam.domain.academic.UniversityType;
import com.lms.exam.tenantmanagement.domain.AssignmentStatus;
import com.lms.exam.tenantmanagement.domain.RoleScopeLevel;
import com.lms.exam.tenantmanagement.domain.SubscriptionPlanCode;
import com.lms.exam.tenantmanagement.domain.TenantStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

public final class TenantDtos {
    private TenantDtos() {
    }

    public record RegisterTenantRequest(
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 100) String tenantKey,
            @Size(max = 60) String shortName,
            @Size(max = 250) String legalName,
            @NotNull UniversityType universityType,
            @Email @Size(max = 200) String email,
            @Size(max = 50) String phone,
            @Size(max = 80) String timezone,
            SubscriptionPlanCode planCode,
            UUID initialAdminUserId,
            boolean activateImmediately
    ) {
    }

    public record TenantStatusTransitionRequest(
            @NotNull TenantStatus status,
            @Size(max = 1000) String reason,
            @NotNull Long version
    ) {
    }

    public record TenantConfigUpdateRequest(
            Map<String, Object> settings,
            Map<String, Boolean> featureFlags,
            @NotNull Long version
    ) {
    }

    public record TenantSummaryResponse(
            UUID id,
            UUID organisationId,
            String tenantKey,
            String code,
            String name,
            String shortName,
            UniversityType universityType,
            String timezone,
            TenantStatus status,
            boolean isDefault,
            String planCode,
            String subscriptionStatus,
            Map<String, Object> settings,
            Map<String, Object> featureFlags,
            Instant activatedAt,
            Instant suspendedAt,
            String suspensionReason,
            Instant createdAt,
            Instant updatedAt,
            long version
    ) {
    }

    public record PlatformOverviewResponse(
            long totalTenants,
            long activeTenants,
            long pendingTenants,
            long suspendedTenants,
            long totalAssignments,
            long totalExaminations,
            long totalStudentsEnrolled,
            Map<String, Long> planDistribution
    ) {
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

    public record SwitchTenantRequest(
            @NotNull UUID universityId
    ) {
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

    public record SubscriptionPlanResponse(
            UUID id,
            String code,
            String name,
            String description,
            int maxStudents,
            int maxAdmins,
            int maxExams,
            int maxConcurrentExams,
            int storageQuotaGb,
            boolean videoRecordingEnabled,
            int recordingRetentionDays,
            boolean aiProctoringEnabled,
            boolean advancedReportingEnabled,
            String status
    ) {
    }

    public record AssignSubscriptionRequest(
            @NotNull SubscriptionPlanCode planCode,
            String status,
            Instant endsAt,
            Map<String, Object> entitlementOverrides
    ) {
    }

    public record UniversitySubscriptionResponse(
            UUID id,
            UUID universityId,
            String planCode,
            String planName,
            String status,
            Instant startsAt,
            Instant endsAt,
            Map<String, Object> entitlementOverrides,
            SubscriptionPlanResponse effectivePlan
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
