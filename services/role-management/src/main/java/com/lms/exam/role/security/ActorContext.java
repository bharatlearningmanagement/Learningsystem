package com.lms.exam.role.security;

import com.lms.exam.role.exception.ApiException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

import java.util.UUID;

@Component
public class ActorContext {
    public UUID userId(JwtAuthenticationToken authentication) {
        return parseUuid(authentication.getToken().getSubject(), "JWT subject");
    }

    public UUID organisationId(JwtAuthenticationToken authentication) {
        String organisationId = authentication.getToken().getClaimAsString("organisation_id");
        if (organisationId == null || organisationId.isBlank()) {
            throw ApiException.badRequest("Authenticated identity has no organisation_id claim");
        }
        return parseUuid(organisationId, "organisation_id claim");
    }

    private UUID parseUuid(String value, String claimName) {
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException | NullPointerException exception) {
            throw ApiException.badRequest("Authenticated " + claimName + " must be a UUID");
        }
    }
}
