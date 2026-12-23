package com.lms.exam.controller.academic;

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
import com.lms.exam.domain.academic.UniversityStatus;
import com.lms.exam.service.academic.UniversityMasterService;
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

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/academic/universities")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'EXAMINER', 'PROCTOR', 'DEPARTMENT', 'CONSULTANT', 'TEAMLEADER', 'CANDIDATE')")
public class UniversityMasterController {
    private final UniversityMasterService service;
    private final ActorContext actorContext;

    public UniversityMasterController(UniversityMasterService service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    @GetMapping
    @Operation(summary = "List universities for the authenticated organisation")
    public Page<UniversityResponse> list(
            @RequestParam(required = false) UniversityStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken authentication) {
        return service.list(actorContext.organisationId(authentication), status, q, page, size);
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
        return service.get(actorContext.organisationId(authentication), universityId);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    @Operation(summary = "Create a university master record with default branding")
    public ResponseEntity<UniversityResponse> create(
            @Valid @RequestBody CreateUniversityRequest request,
            JwtAuthenticationToken authentication,
            HttpServletRequest httpRequest) {
        UniversityResponse created = service.create(
                actorContext.organisationId(authentication),
                actorContext.userId(authentication),
                correlationId(httpRequest),
                request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PutMapping("/{universityId}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    @Operation(summary = "Update a university master record")
    public UniversityResponse update(
            @PathVariable UUID universityId,
            @Valid @RequestBody UpdateUniversityRequest request,
            JwtAuthenticationToken authentication,
            HttpServletRequest httpRequest) {
        return service.update(
                actorContext.organisationId(authentication),
                universityId,
                actorContext.userId(authentication),
                correlationId(httpRequest),
                request);
    }

    @PostMapping("/{universityId}/set-default")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    @Operation(summary = "Set an active university as the organisation default")
    public UniversityResponse setDefault(
            @PathVariable UUID universityId,
            @Valid @RequestBody VersionRequest request,
            JwtAuthenticationToken authentication,
            HttpServletRequest httpRequest) {
        return service.setDefault(
                actorContext.organisationId(authentication),
                universityId,
                actorContext.userId(authentication),
                correlationId(httpRequest),
                request.version());
    }

    @PostMapping("/{universityId}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    @Operation(summary = "Activate or deactivate a university")
    public UniversityResponse changeStatus(
            @PathVariable UUID universityId,
            @Valid @RequestBody StatusChangeRequest request,
            JwtAuthenticationToken authentication,
            HttpServletRequest httpRequest) {
        return service.changeStatus(
                actorContext.organisationId(authentication),
                universityId,
                actorContext.userId(authentication),
                correlationId(httpRequest),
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
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    @Operation(summary = "Update university branding configuration")
    public UniversityBrandingResponse updateBranding(
            @PathVariable UUID universityId,
            @Valid @RequestBody UpdateBrandingRequest request,
            JwtAuthenticationToken authentication,
            HttpServletRequest httpRequest) {
        return service.updateBranding(
                actorContext.organisationId(authentication),
                universityId,
                actorContext.userId(authentication),
                correlationId(httpRequest),
                request);
    }

    @GetMapping("/{universityId}/audit-logs")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    @Operation(summary = "List append-only audit logs for a university")
    public Page<UniversityAuditResponse> auditLogs(
            @PathVariable UUID universityId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken authentication) {
        return service.auditLogs(actorContext.organisationId(authentication), universityId, page, size);
    }

    private UUID correlationId(HttpServletRequest request) {
        Object attribute = request.getAttribute(CorrelationIdFilter.ATTRIBUTE_NAME);
        return attribute instanceof UUID id ? id : null;
    }
}
