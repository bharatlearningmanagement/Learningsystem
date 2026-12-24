package com.lms.exam.controller.proctoring.evidence;

import com.lms.exam.application.ActorContext;
import com.lms.exam.service.proctoring.evidence.EvidenceAccessService;
import com.lms.exam.service.proctoring.evidence.EvidenceRecord;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Provides authorised, audited retrieval of proctoring evidence metadata and content.
 * Candidates may only read their own evidence; privileged reviewers are tenant-scoped.
 */
@RestController
@RequestMapping("/api/v1/proctoring/evidence")
public class EvidenceAccessController {
    private final EvidenceAccessService access;
    private final ActorContext actor;

    public EvidenceAccessController(EvidenceAccessService access, ActorContext actor) {
        this.access = access;
        this.actor = actor;
    }

    @GetMapping("/{evidenceId}")
    @PreAuthorize("hasAnyRole('CANDIDATE', 'ADMIN', 'SUPER_ADMIN', 'PROCTOR', 'INVIGILATOR', 'EXAM_CONTROLLER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN')")
    public EvidenceRecord metadata(@PathVariable UUID evidenceId, JwtAuthenticationToken auth) {
        boolean requireOwnership = isCandidateOnly(auth);
        return access.authorise(actor.organisationId(auth), evidenceId, actor.userId(auth), requireOwnership);
    }

    @GetMapping("/{evidenceId}/content")
    @PreAuthorize("hasAnyRole('CANDIDATE', 'ADMIN', 'SUPER_ADMIN', 'PROCTOR', 'INVIGILATOR', 'EXAM_CONTROLLER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN')")
    public ResponseEntity<byte[]> download(@PathVariable UUID evidenceId, JwtAuthenticationToken auth) {
        boolean requireOwnership = isCandidateOnly(auth);
        EvidenceRecord record = access.authorise(
                actor.organisationId(auth), evidenceId, actor.userId(auth), requireOwnership);
        byte[] content = access.readContent(record);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(record.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "inline; filename=\"" + sanitize(record.originalFilename()) + "\"")
                .header(HttpHeaders.CACHE_CONTROL, "no-store, private")
                .header("X-Content-Type-Options", "nosniff")
                .body(content);
    }

    private static boolean isCandidateOnly(JwtAuthenticationToken auth) {
        return auth.getAuthorities().stream()
                .noneMatch(a -> {
                    String role = a.getAuthority();
                    return ("ROLE_ADMIN".equals(role) || "ROLE_UNIVERSITY_ADMIN".equals(role) || "ROLE_MULTI_UNIVERSITY_ADMIN".equals(role) || "ROLE_PLATFORM_SUPER_ADMIN".equals(role) || "ROLE_EXAM_CONTROLLER".equals(role))
                            || "ROLE_SUPER_ADMIN".equals(role)
                            || "ROLE_PROCTOR".equals(role)
                            || "ROLE_EXAM_CONTROLLER".equals(role);
                });
    }

    private static String sanitize(String filename) {
        return filename == null ? "evidence" : filename.replaceAll("[^A-Za-z0-9._-]", "_");
    }
}
