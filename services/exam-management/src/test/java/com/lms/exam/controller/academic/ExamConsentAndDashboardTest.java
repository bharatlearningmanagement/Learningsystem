package com.lms.exam.controller.academic;

import com.lms.exam.application.ActorContext;
import com.lms.exam.application.ApiException;
import com.lms.exam.tenantmanagement.context.TenantAccessValidator;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ExamConsentAndDashboardTest {

    @Test
    void consentRejectsMissingMandatoryAcknowledgement() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ActorContext actor = mock(ActorContext.class);
        TenantAccessValidator validator = mock(TenantAccessValidator.class);
        ExamConsentController controller = new ExamConsentController(jdbc, actor, validator);

        Jwt jwt = Jwt.withTokenValue("tok")
                .header("alg", "none")
                .subject(UUID.randomUUID().toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        JwtAuthenticationToken auth = new JwtAuthenticationToken(
                jwt, List.of(new SimpleGrantedAuthority("ROLE_STUDENT")));

        ExamConsentController.SubmitConsentRequest req = new ExamConsentController.SubmitConsentRequest(
                UUID.randomUUID(), 1, true, true, false, true, false);

        assertThrows(ApiException.class, () -> controller.acceptConsent(UUID.randomUUID(), req, auth));
    }

    @Test
    void studentDashboardReturnsOnlyStudentNextActions() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        ActorContext actor = mock(ActorContext.class);
        UUID orgId = UUID.randomUUID();
        Jwt jwt = Jwt.withTokenValue("tok")
                .header("alg", "none")
                .subject(UUID.randomUUID().toString())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(300))
                .build();
        JwtAuthenticationToken auth = new JwtAuthenticationToken(
                jwt, List.of(new SimpleGrantedAuthority("ROLE_STUDENT")));
        when(actor.organisationId(auth)).thenReturn(orgId);

        DashboardController controller = new DashboardController(jdbc, actor);
        var actions = controller.nextActions(auth);
        assertEquals(1, actions.size());
        assertEquals("VIEW_MY_EXAMS", actions.getFirst().actionCode());
    }
}
