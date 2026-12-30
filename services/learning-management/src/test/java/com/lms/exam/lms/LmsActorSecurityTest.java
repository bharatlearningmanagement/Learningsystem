package com.lms.exam.lms;

import com.lms.exam.lms.exception.LmsApiException;
import com.lms.exam.lms.security.LmsActor;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class LmsActorSecurityTest {

    private static JwtAuthenticationToken token(UUID userId, String role, UUID uniId) {
        Jwt.Builder b = Jwt.withTokenValue("tok")
                .header("alg", "HS256")
                .subject(userId.toString())
                .claim("role", role)
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300));
        if (uniId != null) b.claim("universityId", uniId.toString());
        return new JwtAuthenticationToken(b.build());
    }

    @Test
    void candidateNormalisesToStudent() {
        UUID user = UUID.randomUUID();
        UUID uni = UUID.randomUUID();
        LmsActor actor = LmsActor.from(token(user, "CANDIDATE", uni), null);
        assertEquals("STUDENT", actor.role());
        assertTrue(actor.isStudent());
        assertFalse(actor.canAuthorContent());
        assertFalse(actor.canApproveSlm());
        assertFalse(actor.canViewReports());
    }

    @Test
    void admissionHierarchyRolesDeniedFromLms() {
        UUID user = UUID.randomUUID();
        UUID uni = UUID.randomUUID();
        for (String role : new String[]{"VENDOR", "TEAMLEADER", "CONSULTANT"}) {
            LmsApiException ex = assertThrows(LmsApiException.class,
                    () -> LmsActor.from(token(user, role, uni), null));
            assertEquals("LMS_ROLE_FORBIDDEN", ex.getCode());
        }
    }

    @Test
    void headerTenantSpoofingBlockedWhenJwtHasUniversityId() {
        UUID user = UUID.randomUUID();
        UUID uniA = UUID.randomUUID();
        UUID uniB = UUID.randomUUID();
        LmsApiException ex = assertThrows(LmsApiException.class,
                () -> LmsActor.from(token(user, "FACULTY", uniA), uniB.toString()));
        assertEquals("TENANT_MISMATCH", ex.getCode());
    }

    @Test
    void missingTenantForNonPlatformRoleRejected() {
        UUID user = UUID.randomUUID();
        assertThrows(LmsApiException.class, () -> LmsActor.from(token(user, "UNIVERSITY_ADMIN", null), null));
    }

    @Test
    void facultyCanAuthorAndGradeButCannotApproveSlm() {
        LmsActor faculty = LmsActor.from(token(UUID.randomUUID(), "FACULTY", UUID.randomUUID()), null);
        assertTrue(faculty.canAuthorContent());
        assertTrue(faculty.canReviewSubmissions());
        assertTrue(faculty.canViewReports());
        assertFalse(faculty.canApproveSlm());
        assertFalse(faculty.canDispatchSlm());
    }

    @Test
    void crossUniversityMatchDenied() {
        UUID uniA = UUID.randomUUID();
        UUID uniB = UUID.randomUUID();
        LmsActor admin = LmsActor.from(token(UUID.randomUUID(), "UNIVERSITY_ADMIN", uniA), null);
        LmsApiException ex = assertThrows(LmsApiException.class, () -> admin.requireUniversityMatch(uniB));
        assertEquals("CROSS_TENANT_DENIED", ex.getCode());
    }

    @Test
    void examControllerCanReadReportsButCannotAuthorOrApprove() {
        LmsActor ec = LmsActor.from(token(UUID.randomUUID(), "EXAM_CONTROLLER", UUID.randomUUID()), null);
        assertTrue(ec.canViewReports());
        assertFalse(ec.canAuthorContent());
        assertFalse(ec.canApproveSlm());
    }
}
