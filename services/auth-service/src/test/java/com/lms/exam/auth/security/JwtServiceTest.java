package com.lms.exam.auth.security;

import com.lms.exam.auth.entity.Role;
import com.lms.exam.auth.entity.User;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {
    private static final String SECRET = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final UUID DEFAULT_ORG_ID = UUID.randomUUID();
    private static final String ISSUER = "emums-auth";
    private static final String AUDIENCE = "emums-platform";

    private final JwtService jwtService = new JwtService(SECRET, 30, 120, DEFAULT_ORG_ID, ISSUER, AUDIENCE);
    private final SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));

    @Test
    void parsesAllClaimsForValidToken() {
        User user = new User();
        user.setRole(Role.UNIVERSITY_ADMIN);
        String token = jwtService.generate(user, "sid-123");

        assertThat(jwtService.userId(token)).isEqualTo(user.getId());
        assertThat(jwtService.organisationId(token)).isEqualTo(DEFAULT_ORG_ID);
        assertThat(jwtService.role(token)).isEqualTo("UNIVERSITY_ADMIN");
        assertThat(jwtService.sessionId(token)).isEqualTo("sid-123");
    }

    @Test
    void rejectsMismatchedIssuerAcrossAllClaimGetters() {
        String token = signedToken("wrong-issuer", AUDIENCE, UUID.randomUUID(), DEFAULT_ORG_ID);

        assertThatThrownBy(() -> jwtService.userId(token))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("issuer or audience");
        assertThatThrownBy(() -> jwtService.organisationId(token))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("issuer or audience");
        assertThatThrownBy(() -> jwtService.role(token))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("issuer or audience");
        assertThatThrownBy(() -> jwtService.sessionId(token))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("issuer or audience");
    }

    @Test
    void rejectsMismatchedAudienceAcrossAllClaimGetters() {
        String token = signedToken(ISSUER, "wrong-audience", UUID.randomUUID(), DEFAULT_ORG_ID);

        assertThatThrownBy(() -> jwtService.userId(token))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("issuer or audience");
        assertThatThrownBy(() -> jwtService.organisationId(token))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("issuer or audience");
        assertThatThrownBy(() -> jwtService.role(token))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("issuer or audience");
        assertThatThrownBy(() -> jwtService.sessionId(token))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("issuer or audience");
    }

    private String signedToken(String iss, String aud, UUID userId, UUID orgId) {
        Date now = new Date();
        return Jwts.builder()
                .issuer(iss)
                .subject(userId.toString())
                .audience().add(aud).and()
                .claim("role", "ADMIN")
                .claim("sid", "sid-1")
                .claim("organisation_id", orgId.toString())
                .issuedAt(now)
                .expiration(new Date(now.getTime() + 60_000))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }
}
