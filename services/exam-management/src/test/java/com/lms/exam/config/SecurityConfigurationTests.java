package com.lms.exam.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class SecurityConfigurationTests {
    @Test
    void mapsTrustedStudentIdentityRoleToCandidateAuthority() {
        Jwt jwt = Jwt.withTokenValue("signed-token")
                .header("alg", "HS256")
                .subject("candidate-id")
                .claim("role", "STUDENT")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build();

        AbstractAuthenticationToken authentication =
                (AbstractAuthenticationToken) new SecurityConfiguration()
                        .jwtAuthenticationConverter().convert(jwt);

        assertThat(authentication.getAuthorities())
                .extracting("authority")
                .contains("ROLE_CANDIDATE")
                .doesNotContain("ROLE_STUDENT");
    }

    @Test
    void onlyRecognisedRoleClaimsBecomeAuthorities() {
        Jwt jwt = Jwt.withTokenValue("signed-token")
                .header("alg", "RS256")
                .subject("candidate-id")
                .claim("role", "UNKNOWN_ADMIN")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build();

        AbstractAuthenticationToken authentication =
                (AbstractAuthenticationToken) new SecurityConfiguration()
                        .jwtAuthenticationConverter().convert(jwt);

        assertThat(authentication.getAuthorities())
                .extracting("authority")
                .doesNotContain("ROLE_UNKNOWN_ADMIN");
    }
}
