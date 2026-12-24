package com.lms.exam.controller;

import com.lms.exam.api.mapper.SettingsMapper;
import com.lms.exam.bean.request.SettingsRequest;
import com.lms.exam.bean.response.SettingsResponse;
import com.lms.exam.bean.response.SettingsValidationResponse;
import com.lms.exam.application.ActorContext;
import com.lms.exam.service.SettingsService;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/exams/{examId}/settings")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'EXAMINER', 'EVALUATOR', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
public class SettingsController {
    private final SettingsService service;
    private final SettingsMapper mapper;
    private final ActorContext actorContext;

    public SettingsController(SettingsService service, SettingsMapper mapper, ActorContext actorContext) {
        this.service = service;
        this.mapper = mapper;
        this.actorContext = actorContext;
    }

    @GetMapping
    @Operation(summary = "Get examination settings")
    public SettingsResponse get(@PathVariable UUID examId, JwtAuthenticationToken authentication) {
        return mapper.toResponse(service.get(actorContext.organisationId(authentication), examId,
                actorContext.userId(authentication), isAdministrator(authentication)));
    }

    @PutMapping
    @Operation(summary = "Update draft examination settings")
    public SettingsResponse update(
            @PathVariable UUID examId, @Valid @RequestBody SettingsRequest request,
            JwtAuthenticationToken authentication) {
        return mapper.toResponse(service.update(actorContext.organisationId(authentication), examId,
                actorContext.userId(authentication), isAdministrator(authentication),
                mapper.toCommand(request)));
    }

    @PostMapping("/validate")
    @Operation(summary = "Validate proposed settings without saving them")
    public SettingsValidationResponse validate(
            @PathVariable UUID examId, @Valid @RequestBody SettingsRequest request,
            JwtAuthenticationToken authentication) {
        service.validateForExam(actorContext.organisationId(authentication), examId,
                actorContext.userId(authentication), isAdministrator(authentication), mapper.toCommand(request));
        return new SettingsValidationResponse(true, java.util.List.of());
    }

    private boolean isAdministrator(JwtAuthenticationToken authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN") || "ROLE_UNIVERSITY_ADMIN".equals(a.getAuthority()) || "ROLE_MULTI_UNIVERSITY_ADMIN".equals(a.getAuthority()) || "ROLE_PLATFORM_SUPER_ADMIN".equals(a.getAuthority()) || "ROLE_EXAM_CONTROLLER".equals(a.getAuthority())
                        || a.getAuthority().equals("ROLE_SUPER_ADMIN"));
    }
}
