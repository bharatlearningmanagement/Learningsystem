package com.sourcecode.exam.auth_service.controller;

import com.sourcecode.exam.auth_service.entity.Department;
import com.sourcecode.exam.auth_service.entity.Role;
import com.sourcecode.exam.auth_service.exception.ApiException;
import com.sourcecode.exam.auth_service.exception.ErrorCode;
import com.sourcecode.exam.auth_service.repository.UserRepository;
import com.sourcecode.exam.auth_service.security.JwtService;
import com.sourcecode.exam.auth_service.security.SessionService;
import com.sourcecode.exam.auth_service.service.DepartmentService;
import io.jsonwebtoken.JwtException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/auth/departments")
public class DepartmentController {
    private final DepartmentService departments;
    private final UserRepository users;
    private final JwtService jwt;
    private final SessionService sessions;
    private final UUID configuredOrganisation;

    public DepartmentController(DepartmentService departments, UserRepository users, JwtService jwt,
            SessionService sessions,
            @Value("${app.default-organisation-id}") UUID configuredOrganisation) {
        this.departments = departments;
        this.users = users;
        this.jwt = jwt;
        this.sessions = sessions;
        this.configuredOrganisation = configuredOrganisation;
    }

    public record CreateDepartmentRequest(@NotBlank @Size(max = 150) String name) {}
    public record DepartmentResponse(UUID id, String name) {
        static DepartmentResponse from(Department department) {
            return new DepartmentResponse(department.getId(), department.getName());
        }
    }
    private record Actor(UUID id, UUID organisationId, Role role) {}

    @GetMapping
    public List<DepartmentResponse> list(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        Actor actor = authenticate(authorization);
        requireAdmin(actor);
        return departments.list(actor.organisationId()).stream().map(DepartmentResponse::from).toList();
    }

    @GetMapping("/mine")
    public List<DepartmentResponse> mine(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        Actor actor = authenticate(authorization);
        if (actor.role() != Role.DEPARTMENT) throw forbidden();
        return departments.memberships(actor.organisationId(), actor.id()).stream()
                .map(DepartmentResponse::from).toList();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DepartmentResponse create(@Valid @RequestBody CreateDepartmentRequest request,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        Actor actor = authenticate(authorization);
        requireAdmin(actor);
        return DepartmentResponse.from(departments.create(actor.organisationId(), actor.id(), request.name()));
    }

    @GetMapping("/{departmentId}/members")
    public java.util.Set<UUID> members(@PathVariable UUID departmentId,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        Actor actor = authenticate(authorization);
        requireAdmin(actor);
        return departments.members(actor.organisationId(), departmentId);
    }

    @PutMapping("/{departmentId}/members/{userId}")
    public ResponseEntity<Void> addMember(@PathVariable UUID departmentId, @PathVariable UUID userId,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        Actor actor = authenticate(authorization);
        requireAdmin(actor);
        departments.addMember(actor.organisationId(), departmentId, userId);
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{departmentId}/members/{userId}")
    public ResponseEntity<Void> removeMember(@PathVariable UUID departmentId, @PathVariable UUID userId,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        Actor actor = authenticate(authorization);
        requireAdmin(actor);
        departments.removeMember(actor.organisationId(), departmentId, userId);
        return ResponseEntity.noContent().build();
    }

    private Actor authenticate(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw ApiException.unauthorized("Authentication required");
        }
        try {
            String token = authorization.substring("Bearer ".length());
            String roleClaim = jwt.role(token);
            if (roleClaim == null || roleClaim.isBlank()) {
                throw ApiException.unauthorized("Invalid or expired access token");
            }
            Role role = Role.valueOf(roleClaim);
            UUID id = jwt.userId(token);
            UUID organisationId = jwt.organisationId(token);
            if (!configuredOrganisation.equals(organisationId)
                    || users.findByIdAndRoleAndActiveTrue(id, role).isEmpty()
                    || !sessions.isCurrent(id, jwt.sessionId(token))) {
                throw ApiException.unauthorized("Account or organisation is invalid");
            }
            return new Actor(id, organisationId, role);
        } catch (JwtException | IllegalArgumentException exception) {
            throw ApiException.unauthorized("Invalid or expired access token");
        }
    }

    private void requireAdmin(Actor actor) {
        if (actor.role() != Role.ADMIN && actor.role() != Role.SUPER_ADMIN) throw forbidden();
    }

    private ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, ErrorCode.ACCESS_DENIED, "Department access denied");
    }
}
