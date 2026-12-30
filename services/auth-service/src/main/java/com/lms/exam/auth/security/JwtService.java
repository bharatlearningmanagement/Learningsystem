package com.lms.exam.auth.security;

import com.lms.exam.auth.entity.User;
import com.lms.exam.auth.entity.*;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {
    private final SecretKey key;
    private final long expiryMinutes;
    private final long rememberMeExpiryMinutes;
    private final UUID defaultOrganisationId;
    private final String issuer;
    private final String audience;

    public JwtService(@Value("${app.jwt.secret}") String secret,
                      @Value("${app.jwt.expiry-minutes}") long expiryMinutes,
                      @Value("${app.jwt.remember-me-expiry-minutes}") long rememberMeExpiryMinutes,
                      @Value("${app.default-organisation-id}") UUID defaultOrganisationId,
                      @Value("${app.jwt.issuer}") String issuer,
                      @Value("${app.jwt.audience}") String audience) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        this.expiryMinutes = expiryMinutes;
        this.rememberMeExpiryMinutes = rememberMeExpiryMinutes;
        this.defaultOrganisationId = defaultOrganisationId;
        this.issuer = issuer;
        this.audience = audience;
    }

    public String generate(User user, String sid) {
        return generate(user, sid, false);
    }

    public String generate(User user, String sid, boolean rememberMe) {
        Date now = new Date();
        long ttlMinutes = rememberMe ? rememberMeExpiryMinutes : expiryMinutes;
        return Jwts.builder()
                .issuer(issuer)
                .subject(user.getId().toString())
                .audience().add(audience).and()
                .claim("role", user.getRole().name())
                .claim("sid", sid)
                .claim("organisation_id", defaultOrganisationId.toString())
                .issuedAt(now)
                .expiration(new Date(now.getTime() + ttlMinutes * 60_000))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }

    public String role(String token) {
        var claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        if (!issuer.equals(claims.getIssuer()) || claims.getAudience() == null
                || !claims.getAudience().contains(audience)) {
            throw new IllegalArgumentException("JWT issuer or audience is invalid");
        }
        return claims.get("role", String.class);
    }

    public UUID organisationId(String token) {
        String organisationId = Jwts.parser().verifyWith(key).build().parseSignedClaims(token)
                .getPayload().get("organisation_id", String.class);
        if (organisationId == null || organisationId.isBlank()) {
            throw new IllegalArgumentException("JWT organisation ID is missing");
        }
        return UUID.fromString(organisationId);
    }

    public UUID userId(String token) {
        String subject = Jwts.parser().verifyWith(key).build().parseSignedClaims(token)
                .getPayload().getSubject();
        if (subject == null || subject.isBlank()) {
            throw new IllegalArgumentException("JWT subject is missing");
        }
        return UUID.fromString(subject);
    }

    public String sessionId(String token) {
        var claims = Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
        if (!issuer.equals(claims.getIssuer()) || claims.getAudience() == null
                || !claims.getAudience().contains(audience)) {
            throw new IllegalArgumentException("JWT issuer or audience is invalid");
        }
        String sessionId = claims.get("sid", String.class);
        if (sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("JWT session ID is missing");
        }
        return sessionId;
    }
}