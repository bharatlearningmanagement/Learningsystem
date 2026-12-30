package com.lms.exam.role.query;

import com.lms.exam.query.model.ExportJobView;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.util.LinkedHashSet;
import java.util.Set;

public final class RoleSecurityQueryHelper {

    private static final Set<String> ADMIN_ALL_EXPORT_ROLES = Set.of(
            "PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN",
            "UNIVERSITY_ADMIN", "ADMIN", "EXAM_CONTROLLER"
    );

    private RoleSecurityQueryHelper() {}

    public static Set<String> callerRoles(JwtAuthenticationToken auth) {
        Set<String> roles = new LinkedHashSet<>();
        if (auth != null) {
            for (GrantedAuthority ga : auth.getAuthorities()) {
                String a = ga.getAuthority();
                if (a != null && a.startsWith("ROLE_")) {
                    roles.add(a.substring(5));
                }
            }
            String claim = auth.getToken().getClaimAsString("role");
            if (claim != null && !claim.isBlank()) {
                roles.add(claim.trim().toUpperCase().replaceFirst("^ROLE_", ""));
            }
        }
        return roles;
    }

    public static String primaryRole(JwtAuthenticationToken auth) {
        if (auth != null) {
            String claim = auth.getToken().getClaimAsString("role");
            if (claim != null && !claim.isBlank()) {
                return claim.trim().toUpperCase().replaceFirst("^ROLE_", "");
            }
        }
        return callerRoles(auth).stream().findFirst().orElse("USER");
    }

    public static boolean canExportAllAuthorised(Set<String> callerRoles) {
        return callerRoles.stream().anyMatch(ADMIN_ALL_EXPORT_ROLES::contains);
    }

    public static ResponseEntity<?> toExportResponse(RoleUnifiedQueryEngine.ExportOutcome outcome) {
        if (outcome.async()) {
            ExportJobView job = outcome.job();
            return ResponseEntity.accepted().body(job);
        }
        var res = outcome.syncResult();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + res.fileName().replace("\"", "_") + "\"")
                .header(HttpHeaders.CONTENT_TYPE, res.contentType())
                .header("X-Export-Query-Digest", res.queryDigest())
                .header("X-Export-Record-Count", String.valueOf(res.recordCount()))
                .body(res.content());
    }

    public static ResponseEntity<byte[]> toDownloadResponse(RoleUnifiedQueryEngine.ExportDownloadPayload payload) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + payload.fileName().replace("\"", "_") + "\"")
                .header(HttpHeaders.CONTENT_TYPE, payload.contentType())
                .header("X-Export-Query-Digest", payload.queryDigest())
                .header("X-Export-Record-Count", String.valueOf(payload.totalRecords()))
                .body(payload.content());
    }
}
