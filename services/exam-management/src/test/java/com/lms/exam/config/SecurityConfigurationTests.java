package com.lms.exam.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import javax.crypto.spec.SecretKeySpec;
import java.time.Instant;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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

    @Test
    void mapsExamAssignmentManagerRolesFromAuthServiceTokens() {
        Jwt jwt = Jwt.withTokenValue("signed-token")
                .header("alg", "HS256")
                .subject("manager-id")
                .claim("role", "DEPARTMENT")
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(60))
                .build();

        AbstractAuthenticationToken authentication =
                (AbstractAuthenticationToken) new SecurityConfiguration()
                        .jwtAuthenticationConverter().convert(jwt);

        assertThat(authentication.getAuthorities())
                .extracting("authority")
                .contains("ROLE_DEPARTMENT");
    }

    @Test
    void jwtDecoderRequiresConfiguredIssuerAndAudience() {
        String secret = "test-only-jwt-secret-with-at-least-32-characters";
        var decoder = new SecurityConfiguration().jwtDecoder(secret, "auth-service", "examination-service");

        assertThat(decoder.decode(signedToken(secret, "auth-service", List.of("examination-service"))))
                .isNotNull();
        assertThatThrownBy(() -> decoder.decode(
                signedToken(secret, "untrusted-service", List.of("examination-service"))))
                .isInstanceOf(BadJwtException.class);
        assertThatThrownBy(() -> decoder.decode(
                signedToken(secret, "auth-service", List.of("another-service"))))
                .isInstanceOf(BadJwtException.class);
    }

    private String signedToken(String secret, String issuer, List<String> audiences) {
        var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        var encoder = NimbusJwtEncoder.withSecretKey(key).algorithm(MacAlgorithm.HS256).build();
        Instant now = Instant.now();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject("test-user")
                .audience(audiences)
                .issuedAt(now)
                .expiresAt(now.plusSeconds(60))
                .build();
        return encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
