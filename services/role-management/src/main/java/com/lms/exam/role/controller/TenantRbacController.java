package com.lms.exam.role.controller;

import com.lms.exam.query.metadata.ResolvedFilterMetadataResponse;
import com.lms.exam.query.model.*;
import com.lms.exam.role.dto.RbacDtos.AssignRoleRequest;
import com.lms.exam.role.dto.RbacDtos.CreateCustomRoleRequest;
import com.lms.exam.role.dto.RbacDtos.PermissionResponse;
import com.lms.exam.role.dto.RbacDtos.RoleResponse;
import com.lms.exam.role.query.RoleQuerySchemas;
import com.lms.exam.role.query.RoleSecurityQueryHelper;
import com.lms.exam.role.query.RoleUnifiedQueryEngine;
import com.lms.exam.role.security.TenantContext;
import com.lms.exam.role.security.TenantContextHolder;
import com.lms.exam.role.security.TenantContextResolver;
import com.lms.exam.role.service.TenantRbacService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping({"/api/v1/tenant", "/api/v1/role-management/tenant"})
@PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN')")
public class TenantRbacController {
    private final TenantRbacService rbacService;
    private final TenantContextResolver resolver;
    private final RoleUnifiedQueryEngine queryEngine;

    public TenantRbacController(TenantRbacService rbacService, TenantContextResolver resolver, RoleUnifiedQueryEngine queryEngine) {
        this.rbacService = rbacService;
        this.resolver = resolver;
        this.queryEngine = queryEngine;
    }

    @GetMapping("/permissions/metadata")
    public ResolvedFilterMetadataResponse permissionsMetadata(JwtAuthenticationToken auth) {
        var roles = RoleSecurityQueryHelper.callerRoles(auth);
        return queryEngine.metadata(RoleQuerySchemas.RES_PERMISSIONS, roles, RoleSecurityQueryHelper.canExportAllAuthorised(roles));
    }

    @PostMapping("/permissions/query")
    public UnifiedQueryResponse<java.util.Map<String, Object>> queryPermissions(
            @RequestBody(required = false) UnifiedQueryRequest request, JwtAuthenticationToken auth) {
        TenantContext ctx = currentContext(auth);
        var scope = permissionsScope(ctx);
        return queryEngine.query(RoleQuerySchemas.RES_PERMISSIONS, request, RoleSecurityQueryHelper.callerRoles(auth), scope.clauses(), scope.params());
    }

    @PostMapping("/permissions/count")
    public CountResponse countPermissions(
            @RequestBody(required = false) UnifiedQueryRequest request, JwtAuthenticationToken auth) {
        TenantContext ctx = currentContext(auth);
        var scope = permissionsScope(ctx);
        return queryEngine.count(RoleQuerySchemas.RES_PERMISSIONS, request, RoleSecurityQueryHelper.callerRoles(auth), scope.clauses(), scope.params());
    }

    @PostMapping("/permissions/exports")
    public ResponseEntity<?> exportPermissions(@RequestBody ExportRequest request, JwtAuthenticationToken auth) {
        TenantContext ctx = currentContext(auth);
        var scope = permissionsScope(ctx);
        var roles = RoleSecurityQueryHelper.callerRoles(auth);
        var outcome = queryEngine.executeExport(
                RoleQuerySchemas.RES_PERMISSIONS, request, ctx.organisationId(), ctx.universityId(),
                ctx.userId(), RoleSecurityQueryHelper.primaryRole(auth), roles,
                RoleSecurityQueryHelper.canExportAllAuthorised(roles), scope.clauses(), scope.params(), "/api/v1/tenant/permissions/exports/jobs"
        );
        return RoleSecurityQueryHelper.toExportResponse(outcome);
    }

    @GetMapping("/roles/metadata")
    public ResolvedFilterMetadataResponse rolesMetadata(JwtAuthenticationToken auth) {
        var roles = RoleSecurityQueryHelper.callerRoles(auth);
        return queryEngine.metadata(RoleQuerySchemas.RES_ROLES, roles, RoleSecurityQueryHelper.canExportAllAuthorised(roles));
    }

    @PostMapping("/roles/query")
    public UnifiedQueryResponse<java.util.Map<String, Object>> queryRoles(
            @RequestBody(required = false) UnifiedQueryRequest request, JwtAuthenticationToken auth) {
        TenantContext ctx = currentContext(auth);
        var scope = rolesScope(ctx);
        return queryEngine.query(RoleQuerySchemas.RES_ROLES, request, RoleSecurityQueryHelper.callerRoles(auth), scope.clauses(), scope.params());
    }

    @PostMapping("/roles/count")
    public CountResponse countRoles(
            @RequestBody(required = false) UnifiedQueryRequest request, JwtAuthenticationToken auth) {
        TenantContext ctx = currentContext(auth);
        var scope = rolesScope(ctx);
        return queryEngine.count(RoleQuerySchemas.RES_ROLES, request, RoleSecurityQueryHelper.callerRoles(auth), scope.clauses(), scope.params());
    }

    @PostMapping("/roles/exports")
    public ResponseEntity<?> exportRoles(@RequestBody ExportRequest request, JwtAuthenticationToken auth) {
        TenantContext ctx = currentContext(auth);
        var scope = rolesScope(ctx);
        var roles = RoleSecurityQueryHelper.callerRoles(auth);
        var outcome = queryEngine.executeExport(
                RoleQuerySchemas.RES_ROLES, request, ctx.organisationId(), ctx.universityId(),
                ctx.userId(), RoleSecurityQueryHelper.primaryRole(auth), roles,
                RoleSecurityQueryHelper.canExportAllAuthorised(roles), scope.clauses(), scope.params(), "/api/v1/tenant/roles/exports/jobs"
        );
        return RoleSecurityQueryHelper.toExportResponse(outcome);
    }

    @GetMapping({"/roles/exports/jobs/{jobId}", "/permissions/exports/jobs/{jobId}"})
    public ExportJobView exportJob(@PathVariable UUID jobId, JwtAuthenticationToken auth) {
        TenantContext ctx = currentContext(auth);
        return queryEngine.getExportJob(jobId, ctx.userId(), ctx.universityId(), ctx.platformAdmin() || RoleSecurityQueryHelper.canExportAllAuthorised(RoleSecurityQueryHelper.callerRoles(auth)), "/api/v1/tenant/roles/exports/jobs");
    }

    @GetMapping({"/roles/exports/jobs/{jobId}/download", "/permissions/exports/jobs/{jobId}/download"})
    public ResponseEntity<byte[]> downloadExportJob(@PathVariable UUID jobId, JwtAuthenticationToken auth) {
        TenantContext ctx = currentContext(auth);
        return RoleSecurityQueryHelper.toDownloadResponse(queryEngine.downloadJob(jobId, ctx.userId(), ctx.universityId(), ctx.platformAdmin() || RoleSecurityQueryHelper.canExportAllAuthorised(RoleSecurityQueryHelper.callerRoles(auth)), "/api/v1/tenant/roles/exports/jobs"));
    }

    private record Scope(java.util.List<String> clauses, java.util.List<Object> params) {}

    private Scope permissionsScope(TenantContext ctx) {
        java.util.List<String> clauses = new java.util.ArrayList<>();
        if (!ctx.platformAdmin()) clauses.add("p.scope_level <> 'PLATFORM'");
        return new Scope(clauses, List.of());
    }

    private Scope rolesScope(TenantContext ctx) {
        java.util.List<String> clauses = new java.util.ArrayList<>();
        java.util.List<Object> params = new java.util.ArrayList<>();
        if (!ctx.platformAdmin()) {
            clauses.add("r.scope_level <> 'PLATFORM'");
            if (ctx.universityId() != null) {
                clauses.add("(r.university_id IS NULL OR r.university_id = ?)");
                params.add(ctx.universityId());
            } else {
                clauses.add("r.university_id IS NULL");
            }
        } else if (ctx.universityId() != null) {
            clauses.add("(r.university_id IS NULL OR r.university_id = ?)");
            params.add(ctx.universityId());
        }
        return new Scope(clauses, params);
    }

    @GetMapping("/permissions")
    @Operation(summary = "List granular permissions available within the caller's scope")
    public List<PermissionResponse> listPermissions(JwtAuthenticationToken authentication) {
        TenantContext ctx = currentContext(authentication);
        return rbacService.listPermissions(ctx.platformAdmin());
    }

    @GetMapping("/roles")
    @Operation(summary = "List system and university-scoped custom roles")
    public List<RoleResponse> listRoles(
            @RequestParam(required = false) UUID universityId,
            JwtAuthenticationToken authentication) {
        TenantContext ctx = currentContext(authentication);
        UUID effectiveUni = ctx.platformAdmin() ? universityId : ctx.universityId();
        return rbacService.listRoles(effectiveUni, ctx.platformAdmin());
    }

    @PostMapping("/roles")
    @Operation(summary = "Create a custom university-scoped role")
    public ResponseEntity<RoleResponse> createRole(
            @Valid @RequestBody CreateCustomRoleRequest request,
            JwtAuthenticationToken authentication) {
        TenantContext ctx = currentContext(authentication);
        return ResponseEntity.status(HttpStatus.CREATED).body(rbacService.createCustomRole(ctx, request));
    }

    @PostMapping("/role-assignments")
    @Operation(summary = "Assign a role to a user's active university membership")
    public ResponseEntity<Void> assignRole(
            @Valid @RequestBody AssignRoleRequest request,
            JwtAuthenticationToken authentication) {
        rbacService.assignRole(currentContext(authentication), request);
        return ResponseEntity.status(HttpStatus.CREATED).build();
    }

    @DeleteMapping("/role-assignments/{assignmentRoleId}")
    @Operation(summary = "Revoke an assigned role from a user-university membership")
    public ResponseEntity<Void> revokeRole(
            @PathVariable UUID assignmentRoleId,
            JwtAuthenticationToken authentication) {
        rbacService.revokeRoleAssignment(currentContext(authentication), assignmentRoleId);
        return ResponseEntity.noContent().build();
    }

    private TenantContext currentContext(JwtAuthenticationToken authentication) {
        return TenantContextHolder.get().orElseGet(() -> resolver.resolve(authentication, null));
    }
}
