package com.lms.exam.role.controller;

import com.lms.exam.role.dto.UserDtos.PermissionPreviewRequest;
import com.lms.exam.role.dto.UserDtos.PermissionPreviewResponse;
import com.lms.exam.role.dto.UserDtos.SaveUserProfileRequest;
import com.lms.exam.role.dto.UserDtos.UserAuditEventResponse;
import com.lms.exam.role.dto.UserDtos.UserProfileResponse;
import com.lms.exam.role.security.ActorContext;
import com.lms.exam.role.security.TenantContextHolder;
import com.lms.exam.role.service.UniversityUserService;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping({"/api/v1/users", "/api/v1/role-management/users"})
@PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'DEPARTMENT_ADMIN')")
public class UniversityUserController {
    private final UniversityUserService userService;
    private final ActorContext actorContext;
    private final TenantAccessValidator tenantAccess;

    public UniversityUserController(
            UniversityUserService userService,
            ActorContext actorContext,
            TenantAccessValidator tenantAccess) {
        this.userService = userService;
        this.actorContext = actorContext;
        this.tenantAccess = tenantAccess;
    }

    @GetMapping
    @Operation(summary = "List university user profiles within caller's authorised scope")
    public List<UserProfileResponse> list(
            @RequestParam(required = false) UUID universityId,
            JwtAuthenticationToken auth) {
        UUID effectiveUni = universityId != null ? universityId : TenantContextHolder.currentUniversityId();
        if (effectiveUni != null) {
            tenantAccess.requireUniversityMatch(effectiveUni);
        }
        return userService.list(actorContext.organisationId(auth), effectiveUni);
    }

    @GetMapping("/{id}")
    public UserProfileResponse getById(@PathVariable UUID id, JwtAuthenticationToken auth) {
        UserProfileResponse profile = userService.getById(actorContext.organisationId(auth), id);
        tenantAccess.requireUniversityMatch(profile.universityId());
        return profile;
    }

    @PostMapping("/drafts")
    @Operation(summary = "Save a university user creation request as DRAFT (no credentials provisioned)")
    public ResponseEntity<UserProfileResponse> saveDraft(
            @Valid @RequestBody SaveUserProfileRequest request,
            JwtAuthenticationToken auth) {
        tenantAccess.requireUniversityMatch(request.universityId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(userService.saveDraft(actorContext.organisationId(auth), actorContext.userId(auth), request));
    }

    @PostMapping
    @Operation(summary = "Create and submit a university user request for approval (no password stored)")
    public ResponseEntity<UserProfileResponse> createAndSubmit(
            @Valid @RequestBody SaveUserProfileRequest request,
            JwtAuthenticationToken auth) {
        tenantAccess.requireUniversityMatch(request.universityId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(userService.createAndSubmit(actorContext.organisationId(auth), actorContext.userId(auth), request));
    }

    @PostMapping("/{id}/submit")
    public UserProfileResponse submitDraft(@PathVariable UUID id, JwtAuthenticationToken auth) {
        UserProfileResponse existing = userService.getById(actorContext.organisationId(auth), id);
        tenantAccess.requireUniversityMatch(existing.universityId());
        return userService.submitDraft(actorContext.organisationId(auth), actorContext.userId(auth), id);
    }

    @PostMapping("/permissions/preview")
    @Operation(summary = "Backend-calculated effective permission preview for selected roles")
    public PermissionPreviewResponse previewPermissions(
            @Valid @RequestBody PermissionPreviewRequest request) {
        tenantAccess.requireUniversityMatch(request.universityId());
        return userService.previewPermissions(request.universityId(), request.roleIds());
    }

    @GetMapping("/{id}/approval-history")
    public List<UserAuditEventResponse> approvalHistory(@PathVariable UUID id, JwtAuthenticationToken auth) {
        UserProfileResponse existing = userService.getById(actorContext.organisationId(auth), id);
        tenantAccess.requireUniversityMatch(existing.universityId());
        return userService.auditHistory(actorContext.organisationId(auth), id);
    }
}
