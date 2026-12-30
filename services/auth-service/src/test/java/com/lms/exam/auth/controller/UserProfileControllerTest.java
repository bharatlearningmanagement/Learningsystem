package com.lms.exam.auth.controller;

import com.lms.exam.auth.crypto.CryptoService;
import com.lms.exam.auth.entity.Role;
import com.lms.exam.auth.entity.User;
import com.lms.exam.auth.exception.ApiException;
import com.lms.exam.auth.repository.UserRepository;
import com.lms.exam.auth.security.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserProfileControllerTest {
    private final UserRepository users = mock(UserRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final JwtService jwt = mock(JwtService.class);
    private final CryptoService crypto = mock(CryptoService.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final UserProfileController controller = new UserProfileController(users, encoder, jwt, crypto, jdbc);

    @Test
    void meAndChangePasswordRejectInactiveUserWithUnauthorized() {
        UUID userId = UUID.randomUUID();
        User inactive = new User();
        inactive.setId(userId);
        inactive.setFullName("Deactivated User");
        inactive.setEmail("inactive@example.edu");
        inactive.setUsername("inactive");
        inactive.setRole(Role.FACULTY);
        inactive.setPasswordHash("hashed");
        inactive.setActive(false);

        when(jwt.userId("token")).thenReturn(userId);
        when(users.findById(userId)).thenReturn(Optional.of(inactive));

        assertThatThrownBy(() -> controller.me("Bearer token"))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));

        assertThatThrownBy(() -> controller.changePassword(
                "Bearer token",
                new UserProfileController.ChangePasswordRequest("oldpass123", "newpass1234")))
                .isInstanceOfSatisfying(ApiException.class, ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.UNAUTHORIZED));

        verify(users, never()).save(any());
    }

    @Test
    void meAndChangePasswordAllowActiveUser() {
        UUID userId = UUID.randomUUID();
        User active = new User();
        active.setId(userId);
        active.setFullName("Active User");
        active.setEmail("active@example.edu");
        active.setUsername("active");
        active.setRole(Role.FACULTY);
        active.setPasswordHash("hashed-old");
        active.setActive(true);

        when(jwt.userId("token")).thenReturn(userId);
        when(users.findById(userId)).thenReturn(Optional.of(active));
        when(encoder.matches("oldpass123", "hashed-old")).thenReturn(true);
        when(encoder.encode("newpass1234")).thenReturn("hashed-new");

        var profile = controller.me("Bearer token");
        assertThat(profile.id()).isEqualTo(userId);
        assertThat(profile.active()).isTrue();

        var res = controller.changePassword(
                "Bearer token",
                new UserProfileController.ChangePasswordRequest("oldpass123", "newpass1234"));
        assertThat(res.message()).contains("Password updated");
        verify(users).save(active);
    }
}
