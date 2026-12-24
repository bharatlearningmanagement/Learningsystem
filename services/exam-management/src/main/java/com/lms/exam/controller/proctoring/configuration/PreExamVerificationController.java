package com.lms.exam.controller.proctoring.configuration;

import com.lms.exam.application.ActorContext;
import com.lms.exam.service.proctoring.configuration.ExamEntryValidationService;
import com.lms.exam.service.proctoring.configuration.ProctoringPolicyService;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class PreExamVerificationController {
    private final ProctoringPolicyService policyService;
    private final ExamEntryValidationService entryValidation;
    private final ActorContext actor;

    public PreExamVerificationController(
            ProctoringPolicyService policyService,
            ExamEntryValidationService entryValidation,
            ActorContext actor) {
        this.policyService = policyService;
        this.entryValidation = entryValidation;
        this.actor = actor;
    }

    @GetMapping("/exams/{examId}/proctoring-policy")
    @PreAuthorize("hasAnyRole('CANDIDATE', 'ADMIN', 'SUPER_ADMIN', 'PROCTOR', 'INVIGILATOR', 'EXAM_CONTROLLER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN')")
    public ProctoringPolicyService.ProctoringPolicy getPolicy(@PathVariable UUID examId, JwtAuthenticationToken auth) {
        return policyService.getPolicy(actor.organisationId(auth), examId);
    }

    @PutMapping("/exams/{examId}/proctoring-policy")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'EXAM_CONTROLLER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN')")
    public ProctoringPolicyService.ProctoringPolicy updatePolicy(
            @PathVariable UUID examId,
            @RequestBody ProctoringPolicyService.ProctoringPolicyRequest request,
            JwtAuthenticationToken auth) {
        return policyService.upsertPolicy(actor.organisationId(auth), examId, actor.userId(auth), request);
    }

    @PostMapping("/candidate/exams/{examId}/device-check")
    @PreAuthorize("hasRole('CANDIDATE')")
    public ExamEntryValidationService.DeviceCheckResult recordDeviceCheck(
            @PathVariable UUID examId,
            @RequestBody ExamEntryValidationService.DeviceCheckSubmission submission,
            JwtAuthenticationToken auth) {
        return entryValidation.recordDeviceCheck(
                actor.organisationId(auth), examId, actor.userId(auth), submission);
    }

    @GetMapping("/candidate/exams/{examId}/entry-validation")
    @PreAuthorize("hasRole('CANDIDATE')")
    public ExamEntryValidationService.EntryValidationResult validateEntry(
            @PathVariable UUID examId, JwtAuthenticationToken auth) {
        return entryValidation.validateEntry(actor.organisationId(auth), examId, actor.userId(auth));
    }
}
