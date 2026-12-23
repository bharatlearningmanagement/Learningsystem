package com.lms.exam.tenantmanagement.controller;

import com.lms.exam.api.CorrelationIdFilter;
import com.lms.exam.application.ActorContext;
import com.lms.exam.tenantmanagement.domain.TenantStatus;
import com.lms.exam.tenantmanagement.dto.TenantDtos.AssignSubscriptionRequest;
import com.lms.exam.tenantmanagement.dto.TenantDtos.PlatformOverviewResponse;
import com.lms.exam.tenantmanagement.dto.TenantDtos.RegisterTenantRequest;
import com.lms.exam.tenantmanagement.dto.TenantDtos.SecurityAuditResponse;
import com.lms.exam.tenantmanagement.dto.TenantDtos.SubscriptionPlanResponse;
import com.lms.exam.tenantmanagement.dto.TenantDtos.TenantConfigUpdateRequest;
import com.lms.exam.tenantmanagement.dto.TenantDtos.TenantStatusTransitionRequest;
import com.lms.exam.tenantmanagement.dto.TenantDtos.TenantSummaryResponse;
import com.lms.exam.tenantmanagement.dto.TenantDtos.UniversitySubscriptionResponse;
import com.lms.exam.tenantmanagement.service.SubscriptionService;
import com.lms.exam.tenantmanagement.service.TenantManagementService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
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
@RequestMapping("/api/v1/platform")
@PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN')")
public class PlatformTenantController {
    private final TenantManagementService tenantService;
    private final SubscriptionService subscriptionService;
    private final ActorContext actorContext;

    public PlatformTenantController(
            TenantManagementService tenantService,
            SubscriptionService subscriptionService,
            ActorContext actorContext) {
        this.tenantService = tenantService;
        this.subscriptionService = subscriptionService;
        this.actorContext = actorContext;
    }

    @GetMapping("/overview")
    @Operation(summary = "Platform operational summary across all university tenants")
    public PlatformOverviewResponse overview() {
        return tenantService.getPlatformOverview();
    }

    @GetMapping("/tenants")
    @Operation(summary = "List all registered university tenants")
    public List<TenantSummaryResponse> listTenants(
            @RequestParam(required = false) TenantStatus status,
            @RequestParam(required = false) String q) {
        return tenantService.listTenants(status, q);
    }

    @GetMapping("/tenants/{universityId}")
    @Operation(summary = "Get university tenant details")
    public TenantSummaryResponse getTenant(@PathVariable UUID universityId) {
        return tenantService.getTenant(universityId);
    }

    @PostMapping("/tenants")
    @Operation(summary = "Register a new university tenant")
    public ResponseEntity<TenantSummaryResponse> registerTenant(
            @Valid @RequestBody RegisterTenantRequest request,
            JwtAuthenticationToken authentication,
            HttpServletRequest httpRequest) {
        TenantSummaryResponse created = tenantService.registerTenant(
                actorContext.organisationId(authentication),
                actorContext.userId(authentication),
                correlationId(httpRequest),
                request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/tenants/{universityId}/status")
    @Operation(summary = "Activate, suspend, or disable a university tenant")
    public TenantSummaryResponse transitionStatus(
            @PathVariable UUID universityId,
            @Valid @RequestBody TenantStatusTransitionRequest request,
            JwtAuthenticationToken authentication,
            HttpServletRequest httpRequest) {
        return tenantService.transitionStatus(
                universityId,
                actorContext.userId(authentication),
                correlationId(httpRequest),
                request);
    }

    @PutMapping("/tenants/{universityId}/config")
    @Operation(summary = "Update tenant settings and feature flags")
    public TenantSummaryResponse updateConfig(
            @PathVariable UUID universityId,
            @Valid @RequestBody TenantConfigUpdateRequest request,
            JwtAuthenticationToken authentication,
            HttpServletRequest httpRequest) {
        return tenantService.updateConfig(
                universityId,
                actorContext.userId(authentication),
                correlationId(httpRequest),
                request);
    }

    @GetMapping("/subscription-plans")
    @Operation(summary = "List available SaaS subscription plans")
    public List<SubscriptionPlanResponse> listPlans() {
        return subscriptionService.listPlans();
    }

    @GetMapping("/tenants/{universityId}/subscription")
    @Operation(summary = "Get subscription assigned to a university tenant")
    public UniversitySubscriptionResponse getSubscription(@PathVariable UUID universityId) {
        return subscriptionService.getSubscription(universityId);
    }

    @PutMapping("/tenants/{universityId}/subscription")
    @Operation(summary = "Assign or update SaaS subscription for a university tenant")
    public UniversitySubscriptionResponse assignSubscription(
            @PathVariable UUID universityId,
            @Valid @RequestBody AssignSubscriptionRequest request,
            JwtAuthenticationToken authentication) {
        TenantSummaryResponse tenant = tenantService.getTenant(universityId);
        return subscriptionService.assignSubscription(
                universityId, tenant.organisationId(), actorContext.userId(authentication), request);
    }

    @GetMapping("/audit-logs")
    @Operation(summary = "Review platform tenant security audit logs")
    public List<SecurityAuditResponse> auditLogs(
            @RequestParam(required = false) UUID universityId,
            @RequestParam(defaultValue = "50") int limit) {
        return tenantService.listSecurityAuditLogs(universityId, limit);
    }

    private UUID correlationId(HttpServletRequest request) {
        Object attribute = request.getAttribute(CorrelationIdFilter.ATTRIBUTE_NAME);
        return attribute instanceof UUID id ? id : null;
    }
}
