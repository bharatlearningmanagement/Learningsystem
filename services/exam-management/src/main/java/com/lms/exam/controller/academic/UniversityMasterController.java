package com.lms.exam.controller.academic;


import com.lms.exam.util.RequestCorrelationUtils;
import com.lms.exam.api.CorrelationIdFilter;
import com.lms.exam.application.ActorContext;
import com.lms.exam.bean.request.academic.UniversityRequests.CreateUniversityRequest;
import com.lms.exam.bean.request.academic.UniversityRequests.StatusChangeRequest;
import com.lms.exam.bean.request.academic.UniversityRequests.UpdateBrandingRequest;
import com.lms.exam.bean.request.academic.UniversityRequests.UpdateUniversityRequest;
import com.lms.exam.bean.request.academic.UniversityRequests.VersionRequest;
import com.lms.exam.bean.response.academic.UniversityResponses.ActiveBrandingResponse;
import com.lms.exam.bean.response.academic.UniversityResponses.UniversityAuditResponse;
import com.lms.exam.bean.response.academic.UniversityResponses.UniversityBrandingResponse;
import com.lms.exam.bean.response.academic.UniversityResponses.UniversityResponse;
import com.lms.exam.service.academic.UniversityMasterService;
import com.lms.exam.tenantmanagement.context.TenantAccessValidator;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/academic/universities")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'EXAMINER', 'EVALUATOR', 'PROCTOR', 'INVIGILATOR', 'DEPARTMENT', 'DEPARTMENT_ADMIN', 'FACULTY', 'CONSULTANT', 'TEAMLEADER', 'VENDOR', 'CANDIDATE', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
public class UniversityMasterController {
    private final UniversityMasterService service;
    private final ActorContext actorContext;
    private final TenantAccessValidator tenantAccess;

    public UniversityMasterController(
            UniversityMasterService service,
            ActorContext actorContext,
            TenantAccessValidator tenantAccess) {
        this.service = service;
        this.actorContext = actorContext;
        this.tenantAccess = tenantAccess;
    }

    @GetMapping
    @Operation(summary = "List universities for the authenticated organisation (scoped to active university for single-tenant roles)")
    public Page<UniversityResponse> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken authentication) {
        Page<UniversityResponse> all = service.list(actorContext.organisationId(authentication), status, q, page, size);
        boolean isGlobal = authentication.getAuthorities().stream().anyMatch(a ->
                "ROLE_PLATFORM_SUPER_ADMIN".equals(a.getAuthority())
                        || "ROLE_SUPER_ADMIN".equals(a.getAuthority())
                        || "ROLE_MULTI_UNIVERSITY_ADMIN".equals(a.getAuthority()));
        UUID activeUniId = com.lms.exam.tenantmanagement.context.TenantContextHolder.currentUniversityId();
        if (!isGlobal && activeUniId != null) {
            List<UniversityResponse> filtered = all.getContent().stream()
                    .filter(u -> activeUniId.equals(u.id()))
                    .toList();
            return new org.springframework.data.domain.PageImpl<>(filtered, all.getPageable(), filtered.size());
        }
        return all;
    }

    @GetMapping("/active-branding")
    @Operation(summary = "Get the default active university and branding for the organisation")
    public ResponseEntity<ActiveBrandingResponse> activeBranding(JwtAuthenticationToken authentication) {
        return service.getActiveBranding(actorContext.organisationId(authentication))
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/{universityId}")
    @Operation(summary = "Get university master details")
    public UniversityResponse get(@PathVariable UUID universityId, JwtAuthenticationToken authentication) {
        tenantAccess.requireUniversityMatch(universityId);
        return service.get(actorContext.organisationId(authentication), universityId);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN')")
    @Operation(summary = "Create a university master record with default branding (Platform Admin only)")
    public ResponseEntity<UniversityResponse> create(
            @Valid @RequestBody CreateUniversityRequest request,
            JwtAuthenticationToken authentication,
            HttpServletRequest httpRequest) {
        UniversityResponse created = service.create(
                actorContext.organisationId(authentication),
                actorContext.userId(authentication),
                RequestCorrelationUtils.correlationId(httpRequest),
                request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{universityId}")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN')")
    @Operation(summary = "Update a university master record (own university or Platform Admin)")
    public UniversityResponse update(
            @PathVariable UUID universityId,
            @Valid @RequestBody UpdateUniversityRequest request,
            JwtAuthenticationToken authentication,
            HttpServletRequest httpRequest) {
        tenantAccess.requireUniversityMatch(universityId);
        return service.update(
                actorContext.organisationId(authentication),
                universityId,
                actorContext.userId(authentication),
                RequestCorrelationUtils.correlationId(httpRequest),
                request);
    }

    @PostMapping("/{universityId}/set-default")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN')")
    @Operation(summary = "Set an active university as the organisation default (Platform Admin only)")
    public UniversityResponse setDefault(
            @PathVariable UUID universityId,
            @Valid @RequestBody VersionRequest request,
            JwtAuthenticationToken authentication,
            HttpServletRequest httpRequest) {
        return service.setDefault(
                actorContext.organisationId(authentication),
                universityId,
                actorContext.userId(authentication),
                RequestCorrelationUtils.correlationId(httpRequest),
                request.version());
    }

    @PostMapping("/{universityId}/status")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN')")
    @Operation(summary = "Activate or deactivate a university (Platform Admin only)")
    public UniversityResponse changeStatus(
            @PathVariable UUID universityId,
            @Valid @RequestBody StatusChangeRequest request,
            JwtAuthenticationToken authentication,
            HttpServletRequest httpRequest) {
        return service.changeStatus(
                actorContext.organisationId(authentication),
                universityId,
                actorContext.userId(authentication),
                RequestCorrelationUtils.correlationId(httpRequest),
                request.version(),
                request.status());
    }

    @GetMapping("/{universityId}/branding")
    @Operation(summary = "Get university branding configuration")
    public UniversityBrandingResponse getBranding(
            @PathVariable UUID universityId,
            JwtAuthenticationToken authentication) {
        return service.getBranding(actorContext.organisationId(authentication), universityId);
    }

    @PutMapping("/{universityId}/branding")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN')")
    @Operation(summary = "Update university branding configuration (own university or Platform Admin)")
    public UniversityBrandingResponse updateBranding(
            @PathVariable UUID universityId,
            @Valid @RequestBody UpdateBrandingRequest request,
            JwtAuthenticationToken authentication,
            HttpServletRequest httpRequest) {
        tenantAccess.requireUniversityMatch(universityId);
        return service.updateBranding(
                actorContext.organisationId(authentication),
                universityId,
                actorContext.userId(authentication),
                RequestCorrelationUtils.correlationId(httpRequest),
                request);
    }

    @GetMapping("/{universityId}/audit-logs")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN')")
    @Operation(summary = "List append-only audit logs for a university (own university or Platform Admin)")
    public Page<UniversityAuditResponse> auditLogs(
            @PathVariable UUID universityId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken authentication) {
        tenantAccess.requireUniversityMatch(universityId);
        return service.auditLogs(actorContext.organisationId(authentication), universityId, page, size);
    }
}
