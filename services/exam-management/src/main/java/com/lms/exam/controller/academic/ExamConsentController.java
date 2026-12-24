package com.lms.exam.controller.academic;

import com.lms.exam.application.ActorContext;
import com.lms.exam.application.ApiException;
import com.lms.exam.tenantmanagement.context.TenantAccessValidator;
import com.lms.exam.tenantmanagement.context.TenantContextHolder;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class ExamConsentController {
    private final JdbcTemplate jdbc;
    private final ActorContext actor;
    private final TenantAccessValidator tenantAccess;

    public ExamConsentController(JdbcTemplate jdbc, ActorContext actor, TenantAccessValidator tenantAccess) {
        this.jdbc = jdbc;
        this.actor = actor;
        this.tenantAccess = tenantAccess;
    }

    public record ExamPolicyResponse(
            UUID id,
            String policyCode,
            int policyVersion,
            String policyTitle,
            String policyContent,
            String instructionsSummary,
            String monitoringDisclosure,
            String privacyNotice,
            String retentionNotice,
            boolean alreadyAccepted) {
    }

    public record SubmitConsentRequest(
            @NotNull UUID policyId,
            int policyVersion,
            boolean instructionsAcknowledged,
            boolean integrityAcknowledged,
            boolean monitoringAcknowledged,
            boolean privacyAcknowledged,
            boolean optionalAnalyticsConsent) {
    }

    public record ConsentAcceptedResponse(
            UUID consentId,
            UUID examinationId,
            UUID policyId,
            int policyVersion,
            Instant acceptedAt) {
    }

    @GetMapping("/policies/examinations/{examId}")
    @PreAuthorize("isAuthenticated()")
    @Operation(summary = "Fetch active examination policy & whether the current user accepted it")
    public ExamPolicyResponse getPolicyForExam(@PathVariable UUID examId, JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        UUID userId = actor.userId(auth);
        UUID activeUniId = TenantContextHolder.currentUniversityId();

        List<Map<String, Object>> policies = jdbc.queryForList("""
                SELECT id, policy_code, policy_version, policy_title, policy_content,
                       instructions_summary, monitoring_disclosure, privacy_notice, retention_notice
                FROM exam_policies
                WHERE organisation_id = ?
                  AND approval_status = 'APPROVED'
                  AND (university_id = ? OR university_id IS NULL)
                ORDER BY CASE WHEN university_id = ? THEN 0 ELSE 1 END,
                         policy_version DESC,
                         effective_from DESC
                LIMIT 1
                """, orgId, activeUniId, activeUniId);

        if (policies.isEmpty()) {
            throw ApiException.notFound("No approved examination policy is configured");
        }
        Map<String, Object> p = policies.getFirst();
        UUID policyId = (UUID) p.get("id");
        int version = ((Number) p.get("policy_version")).intValue();

        Integer count = jdbc.queryForObject("""
                SELECT COUNT(*) FROM student_exam_consents
                WHERE student_id = ? AND examination_id = ? AND policy_id = ? AND policy_version = ?
                """, Integer.class, userId, examId, policyId, version);

        return new ExamPolicyResponse(
                policyId,
                (String) p.get("policy_code"),
                version,
                (String) p.get("policy_title"),
                (String) p.get("policy_content"),
                (String) p.get("instructions_summary"),
                (String) p.get("monitoring_disclosure"),
                (String) p.get("privacy_notice"),
                (String) p.get("retention_notice"),
                count != null && count > 0);
    }

    @PostMapping("/examinations/{examId}/consent")
    @PreAuthorize("isAuthenticated()")
    @Transactional
    @Operation(summary = "Record immutable student acknowledgement of mandatory examination policies")
    public ResponseEntity<ConsentAcceptedResponse> acceptConsent(
            @PathVariable UUID examId,
            @Valid @RequestBody SubmitConsentRequest req,
            JwtAuthenticationToken auth) {
        if (!req.instructionsAcknowledged()
                || !req.integrityAcknowledged()
                || !req.monitoringAcknowledged()
                || !req.privacyAcknowledged()) {
            throw ApiException.badRequest(
                    "All mandatory acknowledgements (instructions, academic integrity, monitoring disclosure, and privacy notice) must be accepted before starting the examination.");
        }

        UUID orgId = actor.organisationId(auth);
        UUID userId = actor.userId(auth);
        UUID uniId = TenantContextHolder.currentUniversityId();
        if (uniId != null) {
            tenantAccess.requireUniversityMatch(uniId);
        }

        Integer policyExists = jdbc.queryForObject("""
                SELECT COUNT(*) FROM exam_policies
                WHERE id = ? AND policy_version = ? AND approval_status = 'APPROVED'
                """, Integer.class, req.policyId(), req.policyVersion());
        if (policyExists == null || policyExists == 0) {
            throw ApiException.notFound("Approved examination policy version not found");
        }

        UUID consentId = UUID.randomUUID();
        Instant acceptedAt = Instant.now();
        jdbc.update("""
                INSERT INTO student_exam_consents (
                    id, organisation_id, university_id, student_id, examination_id,
                    policy_id, policy_version,
                    instructions_acknowledged, integrity_acknowledged,
                    monitoring_acknowledged, privacy_acknowledged,
                    optional_analytics_consent, accepted_at
                ) VALUES (?, ?, ?, ?, ?, ?, ?, TRUE, TRUE, TRUE, TRUE, ?, ?)
                """,
                consentId, orgId, uniId, userId, examId,
                req.policyId(), req.policyVersion(),
                req.optionalAnalyticsConsent(), Timestamp.from(acceptedAt));

        return ResponseEntity.status(HttpStatus.CREATED).body(
                new ConsentAcceptedResponse(consentId, examId, req.policyId(), req.policyVersion(), acceptedAt));
    }
}
