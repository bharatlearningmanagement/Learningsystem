package com.lms.exam.tenantmanagement.controller;

import com.lms.exam.tenantmanagement.context.TenantContext;
import com.lms.exam.tenantmanagement.context.TenantContextHolder;
import com.lms.exam.tenantmanagement.context.TenantContextResolver;
import com.lms.exam.tenantmanagement.dto.TenantDtos.AssignRoleRequest;
import com.lms.exam.tenantmanagement.dto.TenantDtos.CreateCustomRoleRequest;
import com.lms.exam.tenantmanagement.dto.TenantDtos.PermissionResponse;
import com.lms.exam.tenantmanagement.dto.TenantDtos.RoleResponse;
import com.lms.exam.tenantmanagement.service.TenantRbacService;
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
@RequestMapping("/api/v1/tenant")
@PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN')")
public class TenantRbacController {
    private final TenantRbacService rbacService;
    private final TenantContextResolver resolver;

    public TenantRbacController(TenantRbacService rbacService, TenantContextResolver resolver) {
        this.rbacService = rbacService;
        this.resolver = resolver;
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
