package com.lms.exam.controller.proctoring.security;

import com.lms.exam.application.ActorContext;
import com.lms.exam.service.proctoring.security.SecureExamSessionService;
import com.lms.exam.service.proctoring.security.SecureExamSessionService.ScreenShareEvent;
import com.lms.exam.service.proctoring.security.SecureExamSessionService.ScreenShareSessionView;
import com.lms.exam.service.proctoring.security.SecureExamSessionService.SecurityAuditEntry;
import com.lms.exam.service.proctoring.security.SecureExamSessionService.SecuritySessionView;
import com.lms.exam.service.proctoring.security.SecureExamSessionService.TerminationRecordView;
import com.lms.exam.service.proctoring.security.SecureExamSessionService.TerminationTrigger;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1")
public class SecureExamSessionController {
    private final SecureExamSessionService service;
    private final ActorContext actor;

    public SecureExamSessionController(SecureExamSessionService service, ActorContext actor) {
        this.service = service;
        this.actor = actor;
    }

    public record StartScreenShareRequest(@Size(max = 40) String displaySurface) {
    }

    public record ScreenShareEventRequest(
            @NotNull ScreenShareEvent event,
            @Size(max = 1000) String reason) {
    }

    public record WarningRequest(@NotBlank @Size(max = 1000) String message) {
    }

    public record LockRequest(@NotBlank @Size(max = 1000) String reason) {
    }

    public record UnlockRequest(@Size(max = 1000) String notes) {
    }

    public record TerminateRequest(
            @NotNull TerminationTrigger trigger,
            @NotBlank @Size(max = 2000) String reason) {
    }

    // ---- Candidate pre-exam security verification & screen-share lifecycle ----

    @PostMapping("/candidate/exams/{examId}/security/start")
    @PreAuthorize("hasRole('CANDIDATE')")
    public SecuritySessionView startSecurity(@PathVariable UUID examId, JwtAuthenticationToken auth) {
        return service.startOrGet(actor.organisationId(auth), examId, actor.userId(auth));
    }

    @GetMapping("/candidate/exams/{examId}/security/status")
    @PreAuthorize("hasRole('CANDIDATE')")
    public SecuritySessionView securityStatus(@PathVariable UUID examId, JwtAuthenticationToken auth) {
        return service.getStatus(actor.organisationId(auth), examId, actor.userId(auth));
    }

    @PostMapping("/candidate/exams/{examId}/security/verify")
    @PreAuthorize("hasRole('CANDIDATE')")
    public SecuritySessionView verifySecurity(@PathVariable UUID examId, JwtAuthenticationToken auth) {
        return service.verifyReadiness(actor.organisationId(auth), examId, actor.userId(auth));
    }

    @PostMapping("/candidate/exams/{examId}/screen-share/start")
    @PreAuthorize("hasRole('CANDIDATE')")
    public ScreenShareSessionView startScreenShare(
            @PathVariable UUID examId,
            @RequestBody(required = false) StartScreenShareRequest request,
            JwtAuthenticationToken auth) {
        String surface = request == null ? "monitor" : request.displaySurface();
        return service.startScreenShare(actor.organisationId(auth), examId, actor.userId(auth), surface);
    }

    @PostMapping("/candidate/exams/{examId}/screen-share/{screenShareSessionId}/events")
    @PreAuthorize("hasRole('CANDIDATE')")
    public SecuritySessionView reportScreenShareEvent(
            @PathVariable UUID examId,
            @PathVariable UUID screenShareSessionId,
            @Valid @RequestBody ScreenShareEventRequest request,
            JwtAuthenticationToken auth) {
        return service.recordScreenShareEvent(
                actor.organisationId(auth), examId, actor.userId(auth),
                screenShareSessionId, request.event(), request.reason());
    }

    // ---- Authorised proctor / admin controls ----

    @PostMapping("/exams/attempts/{attemptId}/security/warn")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER', 'PROCTOR', 'INVIGILATOR', 'MULTI_UNIVERSITY_ADMIN')")
    public SecuritySessionView warnStudent(
            @PathVariable UUID attemptId,
            @Valid @RequestBody WarningRequest request,
            JwtAuthenticationToken auth) {
        return service.warnStudent(
                actor.organisationId(auth), attemptId, actor.userId(auth), primaryRole(auth), request.message());
    }

    @PostMapping("/exams/attempts/{attemptId}/security/lock")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER', 'PROCTOR', 'INVIGILATOR', 'MULTI_UNIVERSITY_ADMIN')")
    public SecuritySessionView lockAttempt(
            @PathVariable UUID attemptId,
            @Valid @RequestBody LockRequest request,
            JwtAuthenticationToken auth) {
        return service.lockAttempt(
                actor.organisationId(auth), attemptId, actor.userId(auth), primaryRole(auth), request.reason());
    }

    @PostMapping("/exams/attempts/{attemptId}/security/unlock")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER', 'PROCTOR', 'INVIGILATOR', 'MULTI_UNIVERSITY_ADMIN')")
    public SecuritySessionView unlockAttempt(
            @PathVariable UUID attemptId,
            @RequestBody(required = false) UnlockRequest request,
            JwtAuthenticationToken auth) {
        String notes = request == null ? null : request.notes();
        return service.unlockAttempt(
                actor.organisationId(auth), attemptId, actor.userId(auth), primaryRole(auth), notes);
    }

    @PostMapping("/exams/attempts/{attemptId}/security/terminate")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER', 'PROCTOR', 'INVIGILATOR', 'MULTI_UNIVERSITY_ADMIN')")
    public TerminationRecordView terminateAttempt(
            @PathVariable UUID attemptId,
            @Valid @RequestBody TerminateRequest request,
            JwtAuthenticationToken auth) {
        return service.terminateAttempt(
                actor.organisationId(auth), attemptId, actor.userId(auth), primaryRole(auth),
                request.trigger(), request.reason());
    }

    @GetMapping("/exams/{examId}/security/audit")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER', 'PROCTOR', 'INVIGILATOR', 'MULTI_UNIVERSITY_ADMIN')")
    public List<SecurityAuditEntry> auditHistory(
            @PathVariable UUID examId,
            @RequestParam(defaultValue = "100") int limit,
            JwtAuthenticationToken auth) {
        return service.auditHistory(actor.organisationId(auth), examId, limit);
    }

    private String primaryRole(JwtAuthenticationToken auth) {
        return auth.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .filter(a -> a != null && a.startsWith("ROLE_"))
                .map(a -> a.substring(5))
                .findFirst()
                .orElse("PROCTOR");
    }
}
