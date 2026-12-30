package com.lms.exam.role.controller;

import com.lms.exam.query.metadata.ResolvedFilterMetadataResponse;
import com.lms.exam.query.model.*;
import com.lms.exam.role.dto.RbacDtos.CreateUserAssignmentRequest;
import com.lms.exam.role.dto.RbacDtos.UpdateAssignmentStatusRequest;
import com.lms.exam.role.dto.RbacDtos.UserUniversityAssignmentResponse;
import com.lms.exam.role.query.RoleQuerySchemas;
import com.lms.exam.role.query.RoleSecurityQueryHelper;
import com.lms.exam.role.query.RoleUnifiedQueryEngine;
import com.lms.exam.role.security.ActorContext;
import com.lms.exam.role.security.TenantAuthorizationService;
import com.lms.exam.role.security.TenantContextHolder;
import com.lms.exam.role.service.UserUniversityAssignmentService;
import com.lms.exam.role.validator.TenantAccessValidator;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping({"/api/v1/tenant/assignments", "/api/v1/role-management/assignments"})
@PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN')")
public class TenantAssignmentController {
    private final UserUniversityAssignmentService assignmentService;
    private final TenantAccessValidator accessValidator;
    private final TenantAuthorizationService authService;
    private final ActorContext actorContext;
    private final RoleUnifiedQueryEngine queryEngine;

    public TenantAssignmentController(
            UserUniversityAssignmentService assignmentService,
            TenantAccessValidator accessValidator,
            TenantAuthorizationService authService,
            ActorContext actorContext,
            RoleUnifiedQueryEngine queryEngine) {
        this.assignmentService = assignmentService;
        this.accessValidator = accessValidator;
        this.authService = authService;
        this.actorContext = actorContext;
        this.queryEngine = queryEngine;
    }

    @GetMapping("/metadata")
    public ResolvedFilterMetadataResponse metadata(JwtAuthenticationToken auth) {
        var roles = RoleSecurityQueryHelper.callerRoles(auth);
        return queryEngine.metadata(RoleQuerySchemas.RES_ROLE_MAPPINGS, roles, RoleSecurityQueryHelper.canExportAllAuthorised(roles));
    }

    @PostMapping("/query")
    public UnifiedQueryResponse<java.util.Map<String, Object>> unifiedQuery(
            @RequestBody(required = false) UnifiedQueryRequest request, JwtAuthenticationToken auth) {
        var scope = resolveScope(auth);
        return queryEngine.query(RoleQuerySchemas.RES_ROLE_MAPPINGS, request, RoleSecurityQueryHelper.callerRoles(auth), scope.clauses(), scope.params());
    }

    @PostMapping("/count")
    public CountResponse unifiedCount(
            @RequestBody(required = false) UnifiedQueryRequest request, JwtAuthenticationToken auth) {
        var scope = resolveScope(auth);
        return queryEngine.count(RoleQuerySchemas.RES_ROLE_MAPPINGS, request, RoleSecurityQueryHelper.callerRoles(auth), scope.clauses(), scope.params());
    }

    @PostMapping("/exports")
    public ResponseEntity<?> unifiedExport(@RequestBody ExportRequest request, JwtAuthenticationToken auth) {
        var scope = resolveScope(auth);
        var roles = RoleSecurityQueryHelper.callerRoles(auth);
        var outcome = queryEngine.executeExport(
                RoleQuerySchemas.RES_ROLE_MAPPINGS, request, scope.orgId(), scope.uniId(),
                actorContext.userId(auth), RoleSecurityQueryHelper.primaryRole(auth), roles,
                RoleSecurityQueryHelper.canExportAllAuthorised(roles), scope.clauses(), scope.params(), "/api/v1/tenant/assignments/exports/jobs"
        );
        return RoleSecurityQueryHelper.toExportResponse(outcome);
    }

    @GetMapping("/exports/jobs/{jobId}")
    public ExportJobView exportJob(@PathVariable UUID jobId, JwtAuthenticationToken auth) {
        var scope = resolveScope(auth);
        return queryEngine.getExportJob(jobId, actorContext.userId(auth), scope.uniId(),
                RoleSecurityQueryHelper.canExportAllAuthorised(RoleSecurityQueryHelper.callerRoles(auth)), "/api/v1/tenant/assignments/exports/jobs");
    }

    @GetMapping("/exports/jobs/{jobId}/download")
    public ResponseEntity<byte[]> downloadExportJob(@PathVariable UUID jobId, JwtAuthenticationToken auth) {
        var scope = resolveScope(auth);
        return RoleSecurityQueryHelper.toDownloadResponse(queryEngine.downloadJob(jobId, actorContext.userId(auth), scope.uniId(),
                RoleSecurityQueryHelper.canExportAllAuthorised(RoleSecurityQueryHelper.callerRoles(auth)), "/api/v1/tenant/assignments/exports/jobs"));
    }

    private record Scope(UUID orgId, UUID uniId, java.util.List<String> clauses, java.util.List<Object> params) {}

    private Scope resolveScope(JwtAuthenticationToken auth) {
        UUID orgId = actorContext.organisationId(auth);
        UUID uniId = TenantContextHolder.currentUniversityId();
        boolean isPlatform = authService.isPlatformAdmin(auth);
        if (uniId != null) {
            accessValidator.requireUniversityMatch(uniId);
        } else if (!isPlatform) {
            throw com.lms.exam.role.exception.ApiException.badRequest("Active university context (X-Tenant-Id) is required");
        }
        java.util.List<String> clauses = new java.util.ArrayList<>();
        java.util.List<Object> params = new java.util.ArrayList<>();
        clauses.add("a.organisation_id = ?");
        params.add(orgId);
        if (uniId != null) {
            clauses.add("a.university_id = ?");
            params.add(uniId);
        }
        return new Scope(orgId, uniId, clauses, params);
    }

    @GetMapping("/university/{universityId}")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER', 'DEPARTMENT_ADMIN', 'DEPARTMENT', 'FACULTY', 'EXAMINER', 'EVALUATOR', 'CONSULTANT', 'TEAMLEADER')")
    @Operation(summary = "List user memberships for a university tenant")
    public List<UserUniversityAssignmentResponse> listForUniversity(@PathVariable UUID universityId) {
        accessValidator.requireUniversityMatch(universityId);
        return assignmentService.listForUniversity(universityId);
    }

    @GetMapping("/user/{userId}")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN')")
    @Operation(summary = "List all university memberships for a global user")
    public List<UserUniversityAssignmentResponse> listForUser(@PathVariable UUID userId) {
        return assignmentService.listForUser(userId, false);
    }

    @PostMapping
    @Operation(summary = "Assign a global user to a university tenant")
    public ResponseEntity<UserUniversityAssignmentResponse> assign(
            @Valid @RequestBody CreateUserAssignmentRequest request,
            JwtAuthenticationToken authentication) {
        accessValidator.requireUniversityMatch(request.universityId());
        boolean isPlatform = authService.isPlatformAdmin(authentication);
        UserUniversityAssignmentResponse created = assignmentService.assignUser(
                actorContext.userId(authentication), request, isPlatform);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/{assignmentId}/status")
    @Operation(summary = "Activate, suspend, or revoke a user-university membership")
    public UserUniversityAssignmentResponse updateStatus(
            @PathVariable UUID assignmentId,
            @Valid @RequestBody UpdateAssignmentStatusRequest request,
            JwtAuthenticationToken authentication) {
        UserUniversityAssignmentResponse existing = assignmentService.getAssignment(assignmentId);
        accessValidator.requireUniversityMatch(existing.universityId());
        return assignmentService.updateStatus(assignmentId, actorContext.userId(authentication), request);
    }
}
