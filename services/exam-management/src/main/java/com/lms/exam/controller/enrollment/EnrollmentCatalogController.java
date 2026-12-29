package com.lms.exam.controller.enrollment;

import com.lms.exam.service.enrollment.EnrollmentCatalog;
import com.lms.exam.application.ActorContext;
import com.lms.exam.application.ApiException;
import com.lms.exam.bean.request.enrollment.EnrollmentRequests.NameRequest;
import com.lms.exam.tenantmanagement.context.TenantContextHolder;
import org.springframework.jdbc.core.JdbcTemplate;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/enrollment-catalog")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'CANDIDATE', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
public class EnrollmentCatalogController {
    private final EnrollmentCatalog catalog;
    private final ActorContext actor;
    private final JdbcTemplate jdbc;

    public EnrollmentCatalogController(EnrollmentCatalog catalog, ActorContext actor, JdbcTemplate jdbc) {
        this.catalog = catalog;
        this.actor = actor;
        this.jdbc = jdbc;
    }

    @PostMapping("/institutions")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<EnrollmentCatalog.Institution> createInstitution(
            @Valid @RequestBody NameRequest request, JwtAuthenticationToken authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalog.createInstitution(
                actor.organisationId(authentication), actor.userId(authentication), request.name()));
    }

    @PostMapping("/institutions/{institutionId}/courses")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<EnrollmentCatalog.Course> createCourse(@PathVariable UUID institutionId,
            @Valid @RequestBody NameRequest request, JwtAuthenticationToken authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(catalog.createCourse(
                actor.organisationId(authentication), actor.userId(authentication), institutionId, request.name()));
    }

    @GetMapping("/institutions")
    public List<EnrollmentCatalog.Institution> institutions(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken authentication) {
        List<EnrollmentCatalog.Institution> all = catalog.institutions(actor.organisationId(authentication), page, size);
        String activeUniName = resolveScopedUniversityName(authentication);
        if (activeUniName == null) {
            return all;
        }
        return all.stream()
                .filter(i -> i.name().equalsIgnoreCase(activeUniName))
                .toList();
    }

    @GetMapping("/institutions/{institutionId}/courses")
    public List<EnrollmentCatalog.Course> courses(@PathVariable UUID institutionId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken authentication) {
        String activeUniName = resolveScopedUniversityName(authentication);
        if (activeUniName != null) {
            String targetName = jdbc.query(
                    "SELECT name FROM enrollment_institutions WHERE id = ? AND organisation_id = ?",
                    rs -> rs.next() ? rs.getString("name") : null,
                    institutionId, actor.organisationId(authentication));
            if (targetName == null || !targetName.equalsIgnoreCase(activeUniName)) {
                throw ApiException.forbidden("Cross-university access to course catalog is denied");
            }
        }
        return catalog.courses(actor.organisationId(authentication), institutionId, page, size);
    }

    private String resolveScopedUniversityName(JwtAuthenticationToken auth) {
        boolean isGlobal = auth.getAuthorities().stream().anyMatch(a ->
                "ROLE_PLATFORM_SUPER_ADMIN".equals(a.getAuthority())
                        || "ROLE_SUPER_ADMIN".equals(a.getAuthority())
                        || "ROLE_MULTI_UNIVERSITY_ADMIN".equals(a.getAuthority()));
        if (isGlobal) {
            return null;
        }
        UUID activeUniId = TenantContextHolder.currentUniversityId();
        if (activeUniId == null) {
            return null;
        }
        return jdbc.query(
                "SELECT name FROM universities WHERE id = ? AND organisation_id = ?",
                rs -> rs.next() ? rs.getString("name") : null,
                activeUniId, actor.organisationId(auth));
    }
}
