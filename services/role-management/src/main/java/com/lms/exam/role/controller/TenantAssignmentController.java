package com.lms.exam.role.controller;

import com.lms.exam.role.dto.RbacDtos.CreateUserAssignmentRequest;
import com.lms.exam.role.dto.RbacDtos.UpdateAssignmentStatusRequest;
import com.lms.exam.role.dto.RbacDtos.UserUniversityAssignmentResponse;
import com.lms.exam.role.security.ActorContext;
import com.lms.exam.role.security.TenantAuthorizationService;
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

    public TenantAssignmentController(
            UserUniversityAssignmentService assignmentService,
            TenantAccessValidator accessValidator,
            TenantAuthorizationService authService,
            ActorContext actorContext) {
        this.assignmentService = assignmentService;
        this.accessValidator = accessValidator;
        this.authService = authService;
        this.actorContext = actorContext;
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
