package com.sourcecode.exam.auth_service.controller;

import com.sourcecode.exam.auth_service.crypto.CryptoService;
import com.sourcecode.exam.auth_service.entity.Role;
import com.sourcecode.exam.auth_service.entity.User;
import com.sourcecode.exam.auth_service.exception.ApiException;
import com.sourcecode.exam.auth_service.exception.ErrorCode;
import com.sourcecode.exam.auth_service.repository.UserRepository;
import com.sourcecode.exam.auth_service.security.JwtService;
import com.sourcecode.exam.auth_service.security.SessionService;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.swagger.v3.oas.annotations.*;
import io.swagger.v3.oas.annotations.responses.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Authentication", description = "Register and log in")
@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final CryptoService crypto;
    private final SessionService sessions;

    public record RegisterRequest(@NotBlank String fullName,
                                  @Email @NotBlank String email,
                                  @Size(min = 8) String password,
                                  @NotNull Role role) {}

    public record LoginRequest(@Email @NotBlank String email,
                               @NotBlank String password) {}

    public record TokenResponse(String token, String role) {}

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
        User u = users.findByEmailHash(crypto.blindIndex(r.email()))
                .filter(User::isActive)
                .filter(x -> encoder.matches(r.password(), x.getPasswordHash()))
                .orElseThrow(() -> ApiException.unauthorized("Invalid email or password"));
        String sid = sessions.start(u.getId());
        return new TokenResponse(jwt.generate(u, sid), u.getRole().name());
    }
}