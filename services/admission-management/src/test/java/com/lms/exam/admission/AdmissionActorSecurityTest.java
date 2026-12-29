package com.lms.exam.admission;

import com.lms.exam.admission.exception.AdmissionApiException;
import com.lms.exam.admission.security.AdmissionActor;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class AdmissionActorSecurityTest {

    private JwtAuthenticationToken token(UUID userId, String role, UUID uniId) {
        var builder = Jwt.withTokenValue("tok")
                .header("alg", "HS256")
                .subject(userId.toString())
                .claim("role", role)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600));
        if (uniId != null) builder.claim("universityId", uniId.toString());
        return new JwtAuthenticationToken(builder.build());
    }

    @Test
    void extractsHierarchyRolesProperly() {
        UUID uni = UUID.randomUUID();
        assertTrue(AdmissionActor.from(token(UUID.randomUUID(), "DEPARTMENT", uni), null).isDepartmentVerifier());
        assertTrue(AdmissionActor.from(token(UUID.randomUUID(), "DEPARTMENT_ADMIN", uni), null).isDepartmentVerifier());
        assertTrue(AdmissionActor.from(token(UUID.randomUUID(), "CONSULTANT", uni), null).isConsultant());
        assertTrue(AdmissionActor.from(token(UUID.randomUUID(), "TEAMLEADER", uni), null).isTeamLeader());
        assertTrue(AdmissionActor.from(token(UUID.randomUUID(), "VENDOR", uni), null).isVendor());
    }

    @Test
    void platformAndUniversityAdminsAreReadOnlyAndCannotActAsDepartmentVerifier() {
        UUID uni = UUID.randomUUID();
        for (String role : new String[]{"PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN", "UNIVERSITY_ADMIN", "ADMIN"}) {
            AdmissionActor actor = AdmissionActor.from(token(UUID.randomUUID(), role, uni), null);
            assertTrue(actor.isReadOnlyAdmin(), role + " must be read-only");
            assertFalse(actor.isDepartmentVerifier(), role + " must NOT execute Step 7");
            assertTrue(actor.canViewAllInUniversity(), role + " may view university applications");
        }
    }

    @Test
    void nonPlatformRoleRequiresTenantContext() {
        assertThrows(AdmissionApiException.class, () ->
                AdmissionActor.from(token(UUID.randomUUID(), "VENDOR", null), null));
    }

    @Test
    void headerTenantAcceptedWhenClaimMissing() {
        UUID uni = UUID.randomUUID();
        AdmissionActor actor = AdmissionActor.from(token(UUID.randomUUID(), "TEAMLEADER", null), uni.toString());
        assertEquals(uni, actor.universityId());
    }
}
