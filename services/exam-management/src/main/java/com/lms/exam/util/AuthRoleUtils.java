package com.lms.exam.util;

import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.Set;

/**
 * Shared role-checking helpers for controllers using JWT authentication tokens.
 */
public final class AuthRoleUtils {

    public static final Set<String> ADMIN_ROLES = Set.of(
            "ROLE_PLATFORM_SUPER_ADMIN",
            "ROLE_SUPER_ADMIN",
            "ROLE_MULTI_UNIVERSITY_ADMIN",
            "ROLE_UNIVERSITY_ADMIN",
            "ROLE_ADMIN",
            "ROLE_EXAM_CONTROLLER"
    );

    public static final Set<String> ASSIGNMENT_ADMIN_ROLES = Set.of(
            "ROLE_PLATFORM_SUPER_ADMIN",
            "ROLE_SUPER_ADMIN",
            "ROLE_MULTI_UNIVERSITY_ADMIN",
            "ROLE_UNIVERSITY_ADMIN",
            "ROLE_ADMIN",
            "ROLE_EXAM_CONTROLLER",
            "ROLE_DEPARTMENT",
            "ROLE_DEPARTMENT_ADMIN",
            "ROLE_FACULTY",
            "ROLE_CONSULTANT",
            "ROLE_TEAMLEADER"
    );

    public static final Set<String> EXAM_MANAGER_ROLES = Set.of(
            "ROLE_DEPARTMENT",
            "ROLE_DEPARTMENT_ADMIN",
            "ROLE_FACULTY",
            "ROLE_PROCTOR",
            "ROLE_INVIGILATOR",
            "ROLE_EVALUATOR",
            "ROLE_CONSULTANT",
            "ROLE_TEAMLEADER"
    );

    private AuthRoleUtils() {
    }

    public static boolean hasAnyAuthority(JwtAuthenticationToken authentication, Set<String> allowedRoles) {
        if (authentication == null || allowedRoles == null || allowedRoles.isEmpty()) {
            return false;
        }
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> allowedRoles.contains(authority.getAuthority()));
    }

    public static boolean isAdministrator(JwtAuthenticationToken authentication) {
        return hasAnyAuthority(authentication, ADMIN_ROLES);
    }

    public static boolean isAssignmentAdministrator(JwtAuthenticationToken authentication) {
        return hasAnyAuthority(authentication, ASSIGNMENT_ADMIN_ROLES);
    }

    public static boolean isExamManager(JwtAuthenticationToken authentication) {
        return hasAnyAuthority(authentication, EXAM_MANAGER_ROLES);
    }
}
