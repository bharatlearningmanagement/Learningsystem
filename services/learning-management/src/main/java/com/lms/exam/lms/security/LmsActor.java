package com.lms.exam.lms.security;

import com.lms.exam.lms.exception.LmsApiException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Set;
import java.util.UUID;

/**
 * Trusted actor context extracted strictly from the verified JWT token.
 * Rejects missing tenant context for non-platform roles and normalises STUDENT/CANDIDATE.
 */
public record LmsActor(
        UUID userId,
        String role,
        UUID universityId,
        String bearerToken
) {
    private static final Set<String> PLATFORM_ROLES = Set.of("PLATFORM_SUPER_ADMIN", "SUPER_ADMIN");
    private static final Set<String> ADMIN_ROLES = Set.of(
            "PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN",
            "UNIVERSITY_ADMIN", "ADMIN");
    private static final Set<String> APPROVER_ROLES = Set.of(
            "PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "UNIVERSITY_ADMIN", "ADMIN",
            "DEPARTMENT_ADMIN", "DEPARTMENT");
    private static final Set<String> AUTHOR_ROLES = Set.of(
            "PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "UNIVERSITY_ADMIN", "ADMIN",
            "DEPARTMENT_ADMIN", "DEPARTMENT", "FACULTY");
    private static final Set<String> REVIEW_ROLES = Set.of(
            "PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "UNIVERSITY_ADMIN", "ADMIN",
            "DEPARTMENT_ADMIN", "DEPARTMENT", "FACULTY", "EXAMINER", "EVALUATOR");
    private static final Set<String> REPORT_ROLES = Set.of(
            "PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN",
            "UNIVERSITY_ADMIN", "ADMIN", "EXAM_CONTROLLER",
            "DEPARTMENT_ADMIN", "DEPARTMENT", "FACULTY", "EXAMINER", "EVALUATOR");
    private static final Set<String> ADMISSION_HIERARCHY_ONLY_ROLES = Set.of(
            "CONSULTANT", "TEAMLEADER", "VENDOR");
    private static final Set<String> STUDENT_ROLES = Set.of("STUDENT", "CANDIDATE");

    public boolean isPlatformAdmin() { return PLATFORM_ROLES.contains(role); }
    public boolean isAdmin() { return ADMIN_ROLES.contains(role); }
    public boolean isStudent() { return STUDENT_ROLES.contains(role); }
    public boolean canAuthorContent() { return AUTHOR_ROLES.contains(role); }
    public boolean canApproveSlm() { return APPROVER_ROLES.contains(role); }
    public boolean canDispatchSlm() { return APPROVER_ROLES.contains(role); }
    public boolean canReviewSubmissions() { return REVIEW_ROLES.contains(role); }
    public boolean canViewReports() { return REPORT_ROLES.contains(role); }
    public boolean isExamController() { return "EXAM_CONTROLLER".equals(role); }
    public boolean isAdmissionOnlyRole() { return ADMISSION_HIERARCHY_ONLY_ROLES.contains(role); }

    public UUID requireUniversityId() {
        if (universityId == null) {
            throw LmsApiException.badRequest("Active university context (X-Tenant-Id) is required");
        }
        return universityId;
    }

    public void requireUniversityMatch(UUID targetUniversityId) {
        if (targetUniversityId == null) {
            throw LmsApiException.badRequest("Target universityId is required");
        }
        if (universityId != null && !universityId.equals(targetUniversityId)) {
            throw LmsApiException.accessDenied("CROSS_TENANT_DENIED", "Cross-university access is forbidden");
        }
        if (universityId == null && !isPlatformAdmin()) {
            throw LmsApiException.accessDenied("CROSS_TENANT_DENIED", "University context required");
        }
    }

    public static LmsActor from(JwtAuthenticationToken auth, String headerTenantId) {
        if (auth == null || auth.getToken() == null) {
            throw LmsApiException.unauthorized("Authentication token is required");
        }
        UUID userId = parseUuid(auth.getToken().getSubject(), "subject userId");
        String role = auth.getToken().getClaimAsString("role");
        if (role == null || role.isBlank()) {
            throw LmsApiException.forbidden("Role claim missing from token");
        }
        role = role.trim().toUpperCase().replaceFirst("^ROLE_", "");
        if ("CANDIDATE".equals(role)) {
            role = "STUDENT";
        }
        if (ADMISSION_HIERARCHY_ONLY_ROLES.contains(role)) {
            throw LmsApiException.accessDenied("LMS_ROLE_FORBIDDEN",
                    "Admission hierarchy roles (" + role + ") do not have LMS Panel access.");
        }

        UUID claimUniId = null;
        String claimUni = auth.getToken().getClaimAsString("universityId");
        if (claimUni != null && !claimUni.isBlank()) {
            claimUniId = parseUuid(claimUni, "universityId");
        }

        UUID headerUniId = null;
        if (headerTenantId != null && !headerTenantId.isBlank()) {
            headerUniId = parseUuid(headerTenantId, "X-Tenant-Id");
        }

        // Prevent client-supplied header spoofing when JWT binds a single universityId
        if (claimUniId != null && headerUniId != null && !claimUniId.equals(headerUniId) && !PLATFORM_ROLES.contains(role)) {
            throw LmsApiException.accessDenied("TENANT_MISMATCH",
                    "Requested X-Tenant-Id does not match authenticated university membership");
        }

        UUID effectiveUniId = claimUniId != null ? claimUniId : headerUniId;
        if (effectiveUniId == null && !PLATFORM_ROLES.contains(role)) {
            throw LmsApiException.badRequest("Active university context (X-Tenant-Id) is required");
        }

        String rawToken = auth.getToken().getTokenValue();
        String bearer = rawToken == null ? "" : "Bearer " + rawToken;
        return new LmsActor(userId, role, effectiveUniId, bearer);
    }

    private static UUID parseUuid(String raw, String label) {
        try {
            return UUID.fromString(raw.trim());
        } catch (Exception ex) {
            throw LmsApiException.badRequest("Invalid UUID for " + label);
        }
    }
}
