package com.lms.exam.role.controller;

import com.lms.exam.role.dto.RbacDtos.ActiveTenantContextResponse;
import com.lms.exam.role.dto.RbacDtos.SwitchTenantRequest;
import com.lms.exam.role.dto.RbacDtos.UserUniversityAssignmentResponse;
import com.lms.exam.role.security.ActorContext;
import com.lms.exam.role.security.TenantContext;
import com.lms.exam.role.security.TenantContextHolder;
import com.lms.exam.role.security.TenantContextResolver;
import com.lms.exam.role.service.UserUniversityAssignmentService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping({"/api/v1/tenant", "/api/v1/role-management/tenant"})
public class TenantContextController {
    private final UserUniversityAssignmentService assignmentService;
    private final TenantContextResolver resolver;
    private final ActorContext actorContext;

    public TenantContextController(
            UserUniversityAssignmentService assignmentService,
            TenantContextResolver resolver,
            ActorContext actorContext) {
        this.assignmentService = assignmentService;
        this.resolver = resolver;
        this.actorContext = actorContext;
    }

    @GetMapping("/my-universities")
    @Operation(summary = "List active university assignments for the authenticated user")
    public List<UserUniversityAssignmentResponse> myUniversities(JwtAuthenticationToken authentication) {
        UUID userId = actorContext.userId(authentication);
        return assignmentService.listForUser(userId, true);
    }

    @GetMapping("/context")
    @Operation(summary = "Resolve the current active tenant context and effective permissions")
    public ActiveTenantContextResponse currentContext(JwtAuthenticationToken authentication) {
        TenantContext ctx = TenantContextHolder.get()
                .orElseGet(() -> resolver.resolve(authentication, null));
        return toResponse(ctx);
    }

    @PostMapping("/switch")
    @Operation(summary = "Validate and switch active university context, returning refreshed effective permissions")
    public ActiveTenantContextResponse switchUniversity(
            @Valid @RequestBody SwitchTenantRequest request,
            JwtAuthenticationToken authentication) {
        TenantContext resolved = resolver.resolve(authentication, request.universityId());
        return toResponse(resolved);
    }

    private ActiveTenantContextResponse toResponse(TenantContext ctx) {
        return new ActiveTenantContextResponse(
                ctx.userId(),
                ctx.universityId(),
                ctx.organisationId(),
                ctx.tenantKey(),
                ctx.universityName(),
                ctx.platformAdmin(),
                ctx.roles(),
                ctx.permissions()
        );
    }
}
