package com.lms.exam.auth.controller;

import com.lms.exam.auth.crypto.CryptoService;
import com.lms.exam.auth.entity.Role;
import com.lms.exam.auth.entity.User;
import com.lms.exam.auth.entity.CandidateGroup;
import com.lms.exam.auth.exception.ApiException;
import com.lms.exam.auth.exception.ErrorCode;
import com.lms.exam.auth.query.AuthDirectoryQueryService;
import com.lms.exam.auth.repository.UserRepository;
import com.lms.exam.auth.security.JwtService;
import com.lms.exam.auth.security.SessionService;
import com.lms.exam.auth.service.CandidateGroupService;
import com.lms.exam.query.metadata.ResolvedFilterMetadataResponse;
import com.lms.exam.query.model.*;
import org.springframework.http.ResponseEntity;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.responses.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;
import org.springframework.http.HttpHeaders;
import io.jsonwebtoken.JwtException;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
@Tag(name = "Authentication", description = "Register and log in")
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {
    private static final Logger log = LoggerFactory.getLogger(AuthController.class);

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final CryptoService crypto;
    private final SessionService sessions;
    private final CandidateGroupService candidateGroups;
    private final JdbcTemplate jdbc;
    private final AuthDirectoryQueryService directoryQueryService;

    public record RegisterRequest(@NotBlank String fullName,
                                  @Email @NotBlank String email,
                                  @Size(min = 8) String password,
                                  @NotNull Role role) {}

    public record LoginRequest(@NotBlank String email,
                               @NotBlank String password,
                               Boolean rememberMe) {}

    public record TokenResponse(String token, String role) {}
    public record StudentResponse(UUID id, String fullName, String email) {}
    public record ManagedUserResponse(UUID id, String fullName, String email, String role, boolean active) {}
    public record RenameUserRequest(String fullName, @Email String email) {}
    public record CandidateEligibilityResponse(UUID candidateId, boolean eligible) {}
    public record CandidateGroupRequest(@NotBlank @Size(max = 150) String name) {}
    public record CandidateGroupMembersRequest(
            @NotNull @Size(max = 500) List<@NotNull UUID> candidateIds) {}
    public record CandidateGroupResponse(UUID id, String name, int memberCount) {}

    private static final List<Role> EXAM_MANAGEMENT_ROLES =
            List.of(Role.DEPARTMENT, Role.DEPARTMENT_ADMIN, Role.FACULTY,
                    Role.CONSULTANT, Role.TEAMLEADER, Role.EXAMINER, Role.EVALUATOR,
                    Role.ADMIN, Role.SUPER_ADMIN, Role.PLATFORM_SUPER_ADMIN,
                    Role.MULTI_UNIVERSITY_ADMIN, Role.UNIVERSITY_ADMIN, Role.EXAM_CONTROLLER);

    @GetMapping("/students")
    public List<StudentResponse> listStudents(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        requireExamManager(authorization);
        return users.findAllByRoleAndActiveTrue(Role.STUDENT).stream()
                .map(user -> new StudentResponse(user.getId(), user.getFullName(), user.getEmail()))
                .sorted(Comparator.comparing(StudentResponse::fullName, String.CASE_INSENSITIVE_ORDER))
                .toList();
    }

    @GetMapping("/candidates/{candidateId}/eligibility")
    public CandidateEligibilityResponse candidateEligibility(
            @PathVariable UUID candidateId,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        requireExamManager(authorization);
        boolean eligible = users.findByIdAndRoleAndActiveTrue(candidateId, Role.STUDENT).isPresent();
        return new CandidateEligibilityResponse(candidateId, eligible);
    }

    @GetMapping("/groups")
    public List<CandidateGroupResponse> listCandidateGroups(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        requireExamManager(authorization);
        UUID organisationId = organisationId(authorization);
        return candidateGroups.list(organisationId).stream()
                .map(group -> new CandidateGroupResponse(
                        group.getId(), group.getName(), group.getMemberIds().size()))
                .toList();
    }

    @PostMapping("/groups")
    @ResponseStatus(HttpStatus.CREATED)
    public CandidateGroupResponse createCandidateGroup(
            @Valid @RequestBody CandidateGroupRequest request,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        requireExamManager(authorization);
        CandidateGroup group = candidateGroups.create(organisationId(authorization),
                userId(authorization), request.name());
        return new CandidateGroupResponse(group.getId(), group.getName(), 0);
    }

    @PutMapping("/groups/{groupId}/members")
    public CandidateGroupResponse replaceCandidateGroupMembers(
            @PathVariable UUID groupId,
            @Valid @RequestBody CandidateGroupMembersRequest request,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        requireExamManager(authorization);
        CandidateGroup group = candidateGroups.replaceMembers(
                organisationId(authorization), groupId, request.candidateIds());
        return new CandidateGroupResponse(group.getId(), group.getName(), group.getMemberIds().size());
    }

    @GetMapping("/groups/{groupId}/students")
    public List<StudentResponse> listCandidateGroupStudents(
            @PathVariable UUID groupId,
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        requireExamManager(authorization);
        return candidateGroups.students(organisationId(authorization), groupId).stream()
                .map(user -> new StudentResponse(user.getId(), user.getFullName(), user.getEmail()))
                .toList();
    }

    private String requireExamManager(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw ApiException.unauthorized("Authentication required");
        }
        try {
            String role = jwt.role(authorization.substring("Bearer ".length()));
            if (EXAM_MANAGEMENT_ROLES.stream().noneMatch(value -> value.name().equals(role))) {
                throw new ApiException(HttpStatus.FORBIDDEN, ErrorCode.ACCESS_DENIED,
                        "This account cannot manage examination candidate groups or assignments");
            }
            return role;
        } catch (JwtException | IllegalArgumentException exception) {
            throw ApiException.unauthorized("Invalid or expired access token");
        }
    }

    private UUID organisationId(String authorization) {
        try {
            return jwt.organisationId(authorization.substring("Bearer ".length()));
        } catch (JwtException | IllegalArgumentException exception) {
            throw ApiException.unauthorized("Invalid or expired access token");
        }
    }

    private UUID userId(String authorization) {
        try {
            return jwt.userId(authorization.substring("Bearer ".length()));
        } catch (JwtException | IllegalArgumentException exception) {
            throw ApiException.unauthorized("Invalid or expired access token");
        }
    }

    // Development only. Later, restrict to ADMIN and stop accepting role from the caller.
    @Operation(summary = "Register a new user",
            description = "Development only. Will be restricted to ADMIN later.")
	 @ApiResponses({
	     @ApiResponse(responseCode = "201", description = "User created"),
	     @ApiResponse(responseCode = "400", description = "Validation error"),
	     @ApiResponse(responseCode = "409", description = "Email already registered")
	 })
    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public void register(@Valid @RequestBody RegisterRequest r) {
        if (r.role() != Role.STUDENT) {
            throw new ApiException(HttpStatus.FORBIDDEN, ErrorCode.ACCESS_DENIED,
                    "Public registration is limited to student accounts");
        }
        createUser(r);
    }

    @GetMapping("/admin/users/metadata")
    public ResolvedFilterMetadataResponse managedUsersMetadata(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        AuthActor actor = authenticateStaff(authorization);
        return directoryQueryService.metadata(false, actor.role());
    }

    @PostMapping("/admin/users/query")
    public UnifiedQueryResponse<AuthDirectoryQueryService.AuthUserDirectoryRow> queryManagedUsers(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody(required = false) UnifiedQueryRequest request) {
        AuthActor actor = authenticateStaff(authorization);
        return directoryQueryService.query(false, request, actor.role());
    }

    @PostMapping("/admin/users/count")
    public CountResponse countManagedUsers(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody(required = false) UnifiedQueryRequest request) {
        AuthActor actor = authenticateStaff(authorization);
        return directoryQueryService.count(false, request, actor.role());
    }

    @PostMapping("/admin/users/exports")
    public ResponseEntity<byte[]> exportManagedUsers(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody ExportRequest request) {
        AuthActor actor = authenticateStaff(authorization);
        var res = directoryQueryService.export(false, request, actor.userId(), actor.role());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + res.fileName().replace("\"", "_") + "\"")
                .header(HttpHeaders.CONTENT_TYPE, res.contentType())
                .header("X-Export-Query-Digest", res.queryDigest())
                .header("X-Export-Record-Count", String.valueOf(res.recordCount()))
                .body(res.content());
    }

    @GetMapping("/students/metadata")
    public ResolvedFilterMetadataResponse studentsMetadata(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        String actorRole = requireExamManager(authorization);
        return directoryQueryService.metadata(true, actorRole);
    }

    @PostMapping("/students/query")
    public UnifiedQueryResponse<AuthDirectoryQueryService.AuthUserDirectoryRow> queryStudents(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @RequestBody(required = false) UnifiedQueryRequest request) {
        String actorRole = requireExamManager(authorization);
        return directoryQueryService.query(true, request, actorRole);
    }

    @PostMapping("/students/count")
    public CountResponse countStudents(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @RequestBody(required = false) UnifiedQueryRequest request) {
        String actorRole = requireExamManager(authorization);
        return directoryQueryService.count(true, request, actorRole);
    }

    @PostMapping("/students/exports")
    public ResponseEntity<byte[]> exportStudents(
            @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
            @RequestBody ExportRequest request) {
        AuthActor actor = authenticateStaff(authorization);
        var res = directoryQueryService.export(true, request, actor.userId(), actor.role());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + res.fileName().replace("\"", "_") + "\"")
                .header(HttpHeaders.CONTENT_TYPE, res.contentType())
                .header("X-Export-Query-Digest", res.queryDigest())
                .header("X-Export-Record-Count", String.valueOf(res.recordCount()))
                .body(res.content());
    }

    private record AuthActor(UUID userId, String role) {}

    private AuthActor authenticateStaff(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw ApiException.unauthorized("Administrator bearer token is required");
        }
        UUID userId;
        String actorRole;
        try {
            String token = authorization.substring("Bearer ".length());
            actorRole = jwt.role(token);
            userId = jwt.userId(token);
            users.findById(userId).filter(User::isActive)
                    .orElseThrow(() -> ApiException.unauthorized("Administrator account is inactive"));
        } catch (JwtException | IllegalArgumentException exception) {
            throw ApiException.unauthorized("Invalid or expired access token");
        }
        if (!"ADMIN".equals(actorRole) && !"SUPER_ADMIN".equals(actorRole)
                && !"PLATFORM_SUPER_ADMIN".equals(actorRole)
                && !"MULTI_UNIVERSITY_ADMIN".equals(actorRole)
                && !"UNIVERSITY_ADMIN".equals(actorRole)
                && !"EXAM_CONTROLLER".equals(actorRole)
                && !"PROCTOR".equals(actorRole)
                && !"INVIGILATOR".equals(actorRole)
                && !"EXAMINER".equals(actorRole)
                && !"EVALUATOR".equals(actorRole)
                && !"DEPARTMENT_ADMIN".equals(actorRole)
                && !"DEPARTMENT".equals(actorRole)
                && !"FACULTY".equals(actorRole)) {
            throw new ApiException(HttpStatus.FORBIDDEN, ErrorCode.ACCESS_DENIED,
                    "Only authorised staff can access managed accounts");
        }
        return new AuthActor(userId, actorRole);
    }

    @Operation(summary = "List all users with decrypted email addresses for administrators")
    @GetMapping("/admin/users")
    public List<ManagedUserResponse> listManagedUsers(
            @RequestHeader(value = "Authorization", required = false) String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw ApiException.unauthorized("Administrator bearer token is required");
        }
        String actorRole;
        try {
            String token = authorization.substring("Bearer ".length());
            actorRole = jwt.role(token);
            users.findById(jwt.userId(token)).filter(User::isActive)
                    .orElseThrow(() -> ApiException.unauthorized("Administrator account is inactive"));
        } catch (JwtException | IllegalArgumentException exception) {
            throw ApiException.unauthorized("Invalid or expired access token");
        }
        if (!"ADMIN".equals(actorRole) && !"SUPER_ADMIN".equals(actorRole)
                && !"PLATFORM_SUPER_ADMIN".equals(actorRole)
                && !"MULTI_UNIVERSITY_ADMIN".equals(actorRole)
                && !"UNIVERSITY_ADMIN".equals(actorRole)
                && !"EXAM_CONTROLLER".equals(actorRole)
                && !"PROCTOR".equals(actorRole)
                && !"INVIGILATOR".equals(actorRole)
                && !"EXAMINER".equals(actorRole)
                && !"EVALUATOR".equals(actorRole)
                && !"DEPARTMENT_ADMIN".equals(actorRole)
                && !"DEPARTMENT".equals(actorRole)
                && !"FACULTY".equals(actorRole)) {
            throw new ApiException(HttpStatus.FORBIDDEN, ErrorCode.ACCESS_DENIED,
                    "Only authorised staff can list managed accounts");
        }
        return jdbc.query(
                        "SELECT id, full_name, email, role, active FROM users",
                        (rs, rowNum) -> {
                            UUID id = rs.getObject("id", UUID.class);
                            String rawName = rs.getString("full_name");
                            String rawEmail = rs.getString("email");
                            String role = rs.getString("role");
                            boolean active = rs.getBoolean("active");
                            String fullName = safeDecrypt(rawName, id, "full_name", "");
                            String email = safeDecrypt(rawEmail, id, "email", "");
                            return new ManagedUserResponse(
                                    id,
                                    fullName,
                                    email,
                                    role == null ? "STUDENT" : role,
                                    active);
                        })
                .stream()
                .sorted(Comparator.comparing(ManagedUserResponse::role, Comparator.nullsLast(String::compareTo))
                        .thenComparing(ManagedUserResponse::email, Comparator.nullsLast(String.CASE_INSENSITIVE_ORDER)))
                .toList();
    }

    private String safeDecrypt(String stored, UUID userId, String column, String fallback) {
        if (stored == null || stored.isBlank()) {
            return fallback;
        }
        String candidate = stored;
        if (!stored.startsWith("v1:")) {
            // Handle legacy Base64 AES-GCM rows stored without the "v1:" prefix,
            // and never expose raw ciphertext if decryption with the active key fails.
            if (stored.length() >= 28 && !stored.contains(" ") && !stored.contains("@")
                    && stored.matches("^[A-Za-z0-9+/]+=*$")) {
                candidate = "v1:" + stored;
            } else {
                return stored;
            }
        }
        try {
            return crypto.decrypt(candidate);
        } catch (RuntimeException exception) {
            log.warn("Unable to decrypt {} for user {}: {}", column, userId, exception.getMessage());
            return fallback;
        }
    }

    @Operation(summary = "Create a user with a privileged role")
    @PostMapping("/admin/users")
    @ResponseStatus(HttpStatus.CREATED)
    public void createManagedUser(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody RegisterRequest request) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw ApiException.unauthorized("Administrator bearer token is required");
        }
        String actorRole;
        User actor;
        try {
            String token = authorization.substring("Bearer ".length());
            actorRole = jwt.role(token);
            actor = users.findById(jwt.userId(token)).filter(User::isActive)
                    .orElseThrow(() -> ApiException.unauthorized("Administrator account is inactive"));
        } catch (JwtException | IllegalArgumentException exception) {
            throw ApiException.unauthorized("Invalid or expired access token");
        }
        if (!actor.getRole().name().equals(actorRole)) {
            throw ApiException.unauthorized("Administrator token no longer matches the account role");
        }
        if (!"ADMIN".equals(actorRole) && !"SUPER_ADMIN".equals(actorRole)
                && !"PLATFORM_SUPER_ADMIN".equals(actorRole)
                && !"MULTI_UNIVERSITY_ADMIN".equals(actorRole)
                && !"UNIVERSITY_ADMIN".equals(actorRole)) {
            throw new ApiException(HttpStatus.FORBIDDEN, ErrorCode.ACCESS_DENIED,
                    "Only administrators can provision managed accounts");
        }
        if (request.role() == Role.ADMIN || request.role() == Role.SUPER_ADMIN
                || request.role() == Role.PLATFORM_SUPER_ADMIN) {
            if (!"SUPER_ADMIN".equals(actorRole) && !"PLATFORM_SUPER_ADMIN".equals(actorRole)) {
                throw new ApiException(HttpStatus.FORBIDDEN, ErrorCode.ACCESS_DENIED,
                        "Only a super administrator can provision administrator accounts");
            }
        } else if (request.role() != Role.STUDENT
                && request.role() != Role.EXAMINER && request.role() != Role.PROCTOR
                && request.role() != Role.DEPARTMENT && request.role() != Role.CONSULTANT
                && request.role() != Role.TEAMLEADER && request.role() != Role.VENDOR
                && request.role() != Role.MULTI_UNIVERSITY_ADMIN
                && request.role() != Role.UNIVERSITY_ADMIN && request.role() != Role.DEPARTMENT_ADMIN
                && request.role() != Role.FACULTY && request.role() != Role.EXAM_CONTROLLER
                && request.role() != Role.EVALUATOR && request.role() != Role.INVIGILATOR) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED,
                    "Unsupported account role");
        }
        createUser(request);
    }

    @Operation(summary = "Safely rename a user's email and/or display name while preserving user ID and encrypted blind index")
    @PatchMapping("/admin/users/{userId}")
    public ManagedUserResponse renameManagedUser(
            @PathVariable UUID userId,
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @Valid @RequestBody RenameUserRequest request) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw ApiException.unauthorized("Administrator bearer token is required");
        }
        String actorRole;
        User actor;
        try {
            String token = authorization.substring("Bearer ".length());
            actorRole = jwt.role(token);
            actor = users.findById(jwt.userId(token)).filter(User::isActive)
                    .orElseThrow(() -> ApiException.unauthorized("Administrator account is inactive"));
        } catch (JwtException | IllegalArgumentException exception) {
            throw ApiException.unauthorized("Invalid or expired access token");
        }
        if (!actor.getRole().name().equals(actorRole)
                || (!"SUPER_ADMIN".equals(actorRole) && !"PLATFORM_SUPER_ADMIN".equals(actorRole))) {
            throw new ApiException(HttpStatus.FORBIDDEN, ErrorCode.ACCESS_DENIED,
                    "Only a Platform Super Admin can rename user accounts");
        }
        User target = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, ErrorCode.VALIDATION_FAILED, "User not found"));
        if (request.email() != null && !request.email().isBlank()) {
            String nextEmail = request.email().trim().toLowerCase();
            String nextHash = crypto.blindIndex(nextEmail);
            users.findByEmailHash(nextHash)
                    .filter(existing -> !existing.getId().equals(userId))
                    .ifPresent(existing -> {
                        throw ApiException.conflict(ErrorCode.EMAIL_ALREADY_EXISTS, "Email is already registered");
                    });
            target.setEmail(nextEmail);
            target.setEmailHash(nextHash);
        }
        if (request.fullName() != null && !request.fullName().isBlank()) {
            target.setFullName(request.fullName().trim());
        }
        users.save(target);
        return new ManagedUserResponse(
                target.getId(), target.getFullName(), target.getEmail(), target.getRole().name(), target.isActive());
    }

    private void createUser(RegisterRequest r) {
        String email = r.email().trim().toLowerCase();
        String emailHash = crypto.blindIndex(email);
        if (users.findByEmailHash(emailHash).isPresent()) {
            throw ApiException.conflict(ErrorCode.EMAIL_ALREADY_EXISTS, "Email is already registered");
        }
        User u = new User();
        u.setFullName(r.fullName().trim());
        u.setEmail(email);
        u.setEmailHash(emailHash);
        u.setPasswordHash(encoder.encode(r.password()));
        u.setRole(r.role());
        users.save(u);
    }
    
    
    @Operation(summary = "Log in and receive a JWT")
    @ApiResponses({
        @ApiResponse(responseCode = "200", description = "Login successful"),
        @ApiResponse(responseCode = "401", description = "Wrong email or password")
    })
    @PostMapping("/login")
    public TokenResponse login(@Valid @RequestBody LoginRequest r) {
        String identifier = r.email().trim();
        User u = users.findByEmailHash(crypto.blindIndex(identifier.toLowerCase()))
                .or(() -> users.findByUsernameIgnoreCase(identifier))
                .filter(User::isActive)
                .filter(x -> encoder.matches(r.password(), x.getPasswordHash()))
                .orElseThrow(() -> ApiException.unauthorized("Invalid credentials"));
        boolean remember = Boolean.TRUE.equals(r.rememberMe());
        String sid = sessions.start(u.getId(), remember);
        return new TokenResponse(jwt.generate(u, sid, remember), u.getRole().name());
    }

    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@RequestHeader(value = HttpHeaders.AUTHORIZATION, required = false) String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw ApiException.unauthorized("Authentication required");
        }
        String token = authorization.substring("Bearer ".length());
        try {
            sessions.end(jwt.userId(token), jwt.sessionId(token));
        } catch (JwtException | IllegalArgumentException exception) {
            throw ApiException.unauthorized("Invalid or expired access token");
        }
    }
}