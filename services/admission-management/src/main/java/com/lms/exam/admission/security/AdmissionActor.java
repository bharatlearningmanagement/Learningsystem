package com.lms.exam.admission.security;

import com.lms.exam.admission.exception.AdmissionApiException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Set;
import java.util.UUID;

/**
 * Trusted actor context extracted from the verified JWT token.
 */
public record AdmissionActor(
        UUID userId,
        String role,
        UUID universityId
) {
    private static final Set<String> PLATFORM_ROLES = Set.of("PLATFORM_SUPER_ADMIN", "SUPER_ADMIN");
    private static final Set<String> READ_ONLY_ADMIN_ROLES = Set.of(
            "PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN",
            "UNIVERSITY_ADMIN", "ADMIN");
    private static final Set<String> DEPARTMENT_ROLES = Set.of("DEPARTMENT_ADMIN", "DEPARTMENT");

    public boolean isPlatformAdmin() { return PLATFORM_ROLES.contains(role); }
    public boolean isReadOnlyAdmin() { return READ_ONLY_ADMIN_ROLES.contains(role); }
    public boolean isDepartmentVerifier() { return DEPARTMENT_ROLES.contains(role); }
    public boolean canViewAllInUniversity() { return isDepartmentVerifier() || isReadOnlyAdmin(); }
    public boolean isConsultant() { return "CONSULTANT".equals(role); }
    public boolean isTeamLeader() { return "TEAMLEADER".equals(role); }
    public boolean isVendor() { return "VENDOR".equals(role); }

    public static AdmissionActor from(JwtAuthenticationToken auth, String headerTenantId) {
        if (auth == null || auth.getToken() == null) {
            throw AdmissionApiException.forbidden("Authentication token is required");
        }
        String sub = auth.getToken().getSubject();
        UUID userId = parseUuid(sub, "subject userId");
        String role = auth.getToken().getClaimAsString("role");
        if (role == null || role.isBlank()) {
            throw AdmissionApiException.forbidden("Role claim missing from token");
        }
        role = role.trim().toUpperCase().replaceFirst("^ROLE_", "");

        UUID uniId = null;
        String claimUni = auth.getToken().getClaimAsString("universityId");
        if (claimUni != null && !claimUni.isBlank()) {
            uniId = parseUuid(claimUni, "universityId");
        }
        if (uniId == null && headerTenantId != null && !headerTenantId.isBlank()) {
            uniId = parseUuid(headerTenantId, "X-Tenant-Id");
        }
        if (uniId == null && !PLATFORM_ROLES.contains(role)) {
            throw AdmissionApiException.badRequest("Active university context (X-Tenant-Id) is required");
        }
        return new AdmissionActor(userId, role, uniId);
    }

    private static UUID parseUuid(String raw, String label) {
        try {
            return UUID.fromString(raw.trim());
        } catch (Exception ex) {
            throw AdmissionApiException.badRequest("Invalid UUID for " + label);
        }
    }
}
