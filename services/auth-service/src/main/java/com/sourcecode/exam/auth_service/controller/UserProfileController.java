package com.sourcecode.exam.auth_service.controller;

import com.sourcecode.exam.auth_service.crypto.CryptoService;
import com.sourcecode.exam.auth_service.entity.User;
import com.sourcecode.exam.auth_service.exception.ApiException;
import com.sourcecode.exam.auth_service.exception.ErrorCode;
import com.sourcecode.exam.auth_service.repository.UserRepository;
import com.sourcecode.exam.auth_service.security.JwtService;
import io.jsonwebtoken.JwtException;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class UserProfileController {
    private static final SecureRandom RANDOM = new SecureRandom();

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final JwtService jwt;
    private final CryptoService crypto;
    private final JdbcTemplate jdbc;

    public record ProfileResponse(UUID id, String fullName, String email, String username,
                                  String phone, String role, boolean active) {}
    public record ChangePasswordRequest(@NotBlank String currentPassword,
                                        @NotBlank @Size(min = 8, max = 128) String newPassword) {}
    public record ForgotPasswordRequest(@NotBlank String identifier) {}
    public record ForgotPasswordResponse(String message) {}
    public record ResetPasswordRequest(@NotBlank String token,
                                       @NotBlank @Size(min = 8, max = 128) String newPassword) {}

    @GetMapping("/me")
    public ProfileResponse me(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization) {
        UUID userId = requireUserId(authorization);
        User user = users.findById(userId)
                .orElseThrow(() -> ApiException.unauthorized("Account not found"));
        return new ProfileResponse(user.getId(), user.getFullName(), user.getEmail(),
                user.getUsername(), user.getPhone(), user.getRole().name(), user.isActive());
    }

    @PostMapping("/change-password")
    @Transactional
    public ForgotPasswordResponse changePassword(@RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
                                                 @Valid @RequestBody ChangePasswordRequest request) {
        UUID userId = requireUserId(authorization);
        User user = users.findById(userId)
                .orElseThrow(() -> ApiException.unauthorized("Account not found"));
        if (!encoder.matches(request.currentPassword(), user.getPasswordHash())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, "Current password is incorrect");
        }
        user.setPasswordHash(encoder.encode(request.newPassword()));
        users.save(user);
        return new ForgotPasswordResponse("Password updated successfully");
    }

    @PostMapping("/forgot-password")
    @Transactional
    public ForgotPasswordResponse forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        String id = request.identifier().trim();
        User user = users.findByUsernameIgnoreCase(id)
                .or(() -> users.findByEmailHash(crypto.blindIndex(id.toLowerCase(java.util.Locale.ROOT))))
                .orElse(null);
        if (user != null && user.isActive()) {
            byte[] raw = new byte[32];
            RANDOM.nextBytes(raw);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
            String tokenHash = sha256Hex(token);
            jdbc.update("""
                    INSERT INTO password_reset_tokens (id, user_id, token_hash, expires_at)
                    VALUES (?, ?, ?, ?)
                    """, UUID.randomUUID(), user.getId(), tokenHash,
                    Timestamp.from(Instant.now().plus(30, ChronoUnit.MINUTES)));
        }
        // Generic response prevents account enumeration
        return new ForgotPasswordResponse("If a matching active account exists, a password reset link has been issued");
    }

    @PostMapping("/reset-password")
    @Transactional
    public ForgotPasswordResponse resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        String tokenHash = sha256Hex(request.token().trim());
        List<Object[]> rows = jdbc.query("""
                SELECT id, user_id, expires_at, used_at FROM password_reset_tokens WHERE token_hash = ? FOR UPDATE
                """, (rs, row) -> new Object[]{
                rs.getObject("id", UUID.class),
                rs.getObject("user_id", UUID.class),
                rs.getTimestamp("expires_at").toInstant(),
                rs.getTimestamp("used_at")}, tokenHash);
        if (rows.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, "Invalid or expired reset token");
        }
        Object[] rowData = rows.get(0);
        UUID tokenId = (UUID) rowData[0];
        UUID userId = (UUID) rowData[1];
        Instant expiresAt = (Instant) rowData[2];
        if (rowData[3] != null || expiresAt.isBefore(Instant.now())) {
            throw new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, "Invalid or expired reset token");
        }
        User user = users.findById(userId)
                .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, ErrorCode.VALIDATION_FAILED, "Account not found"));
        user.setPasswordHash(encoder.encode(request.newPassword()));
        users.save(user);
        jdbc.update("UPDATE password_reset_tokens SET used_at = CURRENT_TIMESTAMP WHERE id = ?", tokenId);
        return new ForgotPasswordResponse("Password has been reset successfully");
    }

    private UUID requireUserId(String authorization) {
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw ApiException.unauthorized("Authentication required");
        }
        try {
            return jwt.userId(authorization.substring("Bearer ".length()));
        } catch (JwtException | IllegalArgumentException ex) {
            throw ApiException.unauthorized("Invalid or expired access token");
        }
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }
}
