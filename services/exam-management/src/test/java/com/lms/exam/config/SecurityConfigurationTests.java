package com.lms.exam.config;

import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jose.jws.SignatureAlgorithm;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import com.sun.net.httpserver.HttpServer;

import javax.crypto.spec.SecretKeySpec;
import java.net.InetSocketAddress;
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

    @Test
    void keycloakDecoderVerifiesSignatureIssuerAudienceAndExpiry() throws Exception {
        RSAKey signingKey = new RSAKeyGenerator(2048).keyID("test-key").generate();
        RSAKey otherKey = new RSAKeyGenerator(2048).keyID("unknown-key").generate();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/certs", exchange -> {
            byte[] body = new JWKSet(signingKey.toPublicJWK()).toString()
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) {
                output.write(body);
            }
        });
        server.start();
        try {
            String issuer = "https://keycloak.example/realms/exams";
            var decoder = new SecurityConfiguration().keycloakJwtDecoder(
                    issuer, "http://127.0.0.1:" + server.getAddress().getPort() + "/certs",
                    "examination-service");
            Instant now = Instant.now();
            assertThat(decoder.decode(rsaToken(signingKey, issuer, "examination-service",
                    now.plusSeconds(60)))).isNotNull();
            assertThatThrownBy(() -> decoder.decode(rsaToken(otherKey, issuer, "examination-service",
                    now.plusSeconds(60)))).isInstanceOf(org.springframework.security.oauth2.jwt.JwtException.class);
            assertThatThrownBy(() -> decoder.decode(rsaToken(signingKey, "https://untrusted.example",
                    "examination-service", now.plusSeconds(60)))).isInstanceOf(BadJwtException.class);
            assertThatThrownBy(() -> decoder.decode(rsaToken(signingKey, issuer, "other-service",
                    now.plusSeconds(60)))).isInstanceOf(BadJwtException.class);
            assertThatThrownBy(() -> decoder.decode(rsaToken(signingKey, issuer, "examination-service",
                    now.minusSeconds(120)))).isInstanceOf(BadJwtException.class);
        } finally {
            server.stop(0);
        }
    }

    @Test
    void mapsKeycloakRealmRoles() {
        Jwt jwt = Jwt.withTokenValue("signed-token")
                .header("alg", "RS256")
                .subject("examiner-id")
                .claim("realm_access", Map.of("roles", List.of("EXAMINER", "other-role")))
                .build();
        var authentication = new SecurityConfiguration().jwtAuthenticationConverter().convert(jwt);
        assertThat(authentication.getAuthorities()).extracting("authority")
                .contains("ROLE_EXAMINER").doesNotContain("ROLE_other-role");
    }

    private String rsaToken(RSAKey key, String issuer, String audience, Instant expiry) {
        var encoder = new NimbusJwtEncoder(new ImmutableJWKSet<>(new JWKSet(key)));
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer).subject("test-user").audience(List.of(audience))
                .issuedAt(Instant.now().minusSeconds(180)).expiresAt(expiry).build();
        return encoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(SignatureAlgorithm.RS256).keyId(key.getKeyID()).build(), claims))
                .getTokenValue();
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
