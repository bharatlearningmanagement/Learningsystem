package com.lms.exam.controller;

import com.lms.exam.bean.request.SectionRuleRequest;
import com.lms.exam.bean.response.SectionRuleResponse;
import com.lms.exam.application.ActorContext;
import com.lms.exam.service.SectionRuleService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/exams/{examId}/sections/{sectionId}/rule")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'EXAMINER', 'EVALUATOR', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
public class SectionRuleController {
    private final SectionRuleService service;
    private final ActorContext actorContext;

    public SectionRuleController(SectionRuleService service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    @GetMapping
    @Operation(summary = "Get question-selection rules for an examination section")
    public SectionRuleResponse get(
            @PathVariable UUID examId, @PathVariable UUID sectionId, JwtAuthenticationToken authentication) {
        return service.get(actorContext.organisationId(authentication), examId, sectionId,
                actorContext.userId(authentication), isAdministrator(authentication));
    }

    @PutMapping
    @Operation(summary = "Set question-selection rules for a draft examination section")
    public SectionRuleResponse update(
            @PathVariable UUID examId, @PathVariable UUID sectionId,
            @Valid @RequestBody SectionRuleRequest request, JwtAuthenticationToken authentication) {
        return service.update(actorContext.organisationId(authentication), examId, sectionId,
                actorContext.userId(authentication), isAdministrator(authentication), request);
    }

    private boolean isAdministrator(JwtAuthenticationToken authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> Set.of("ROLE_PLATFORM_SUPER_ADMIN", "ROLE_SUPER_ADMIN", "ROLE_MULTI_UNIVERSITY_ADMIN", "ROLE_UNIVERSITY_ADMIN", "ROLE_ADMIN", "ROLE_EXAM_CONTROLLER")
                        .contains(authority.getAuthority()));
    }
}
