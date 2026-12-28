package com.lms.exam.role.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public final class UserDtos {
    private UserDtos() {
    }

    public record SaveUserProfileRequest(
            @NotNull UUID universityId,
            @NotBlank @Size(min = 2, max = 100) String firstName,
            @Size(max = 100) String middleName,
            @NotBlank @Size(max = 100) String lastName,
            @Size(max = 250) String displayName,
            @NotBlank @Email @Size(max = 200) String officialEmail,
            @Size(max = 30) String mobileNumber,
            @Size(max = 20) String preferredLanguage,
            @Size(max = 60) String employeeId,
            @Size(max = 120) String designation,
            @NotBlank @Size(min = 3, max = 100) String username,
            @NotBlank String loginMethod,
            @Size(min = 8, max = 128) String temporaryPassword,
            Boolean mustChangePassword,
            LocalDate accountExpiryDate,
            @NotBlank String userType,
            @NotBlank String roleScope,
            List<UUID> assignedRoleIds,
            UUID primaryRoleId,
            List<UUID> assignedDepartmentIds,
            UUID primaryDepartmentId,
            LocalDate roleEffectiveDate,
            LocalDate roleExpiryDate,
            @NotBlank String membershipType,
            LocalDate membershipStartDate,
            LocalDate membershipEndDate,
            boolean primaryUniversity,
            @Size(max = 2000) String requestComments
    ) {}

    public record UserProfileResponse(
            UUID id,
            UUID authUserId,
            UUID organisationId,
            UUID universityId,
            String username,
            String loginMethod,
            String firstName,
            String middleName,
            String lastName,
            String displayName,
            String officialEmail,
            String mobileNumber,
            String preferredLanguage,
            String employeeId,
            String designation,
            String userType,
            String roleScope,
            String membershipType,
            LocalDate membershipStartDate,
            LocalDate membershipEndDate,
            boolean primaryUniversity,
            LocalDate accountExpiryDate,
            LocalDate roleEffectiveDate,
            LocalDate roleExpiryDate,
            UUID primaryDepartmentId,
            UUID primaryRoleId,
            String approvalStatus,
            String activationStatus,
            String credentialProvisioningStatus,
            String requestComments,
            UUID createdBy,
            Instant createdAt,
            Instant updatedAt,
            long version
    ) {}

    public record PermissionPreviewRequest(
            @NotNull UUID universityId,
            @NotNull List<UUID> roleIds
    ) {}

    public record PermissionPreviewResponse(
            UUID universityId,
            List<String> roleCodes,
            Set<String> effectivePermissions
    ) {}

    public record UserAuditEventResponse(
            UUID id,
            UUID userProfileId,
            UUID actorId,
            String action,
            String details,
            Instant occurredAt
    ) {}
}
