package com.lms.exam.controller;

import com.lms.exam.api.CorrelationIdFilter;
import com.lms.exam.bean.response.ProctorAlertResponse;
import com.lms.exam.application.ActorContext;
import com.lms.exam.application.ApiException;
import com.lms.exam.service.ExaminationService;
import com.lms.exam.service.ProctorAlertService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/exams/{examId}/proctor-alerts")
@PreAuthorize("hasAnyRole('PROCTOR', 'INVIGILATOR', 'EXAMINER', 'EVALUATOR', 'ADMIN', 'SUPER_ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
public class ProctorAlertController {
    private final ProctorAlertService alerts;
    private final ActorContext actorContext;
    private final ExaminationService examinations;

    public ProctorAlertController(ProctorAlertService alerts, ActorContext actorContext,
                                  ExaminationService examinations) {
        this.alerts = alerts;
        this.actorContext = actorContext;
        this.examinations = examinations;
    }

    @GetMapping
    public Page<ProctorAlertResponse> list(@PathVariable UUID examId,
            @RequestParam(defaultValue = "true") boolean unacknowledgedOnly,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken authentication) {
        if (page < 0 || size < 1 || size > 100) {
            throw ApiException.badRequest("page must be >= 0 and size must be from 1 to 100");
        }
        requireAccess(examId, authentication);
        return alerts.list(actorContext.organisationId(authentication), examId, unacknowledgedOnly,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "receivedAt", "id")));
    }

    @PostMapping("/{eventId}/acknowledge")
    public ResponseEntity<Void> acknowledge(@PathVariable UUID examId, @PathVariable UUID eventId,
            JwtAuthenticationToken authentication, HttpServletRequest request) {
        requireAccess(examId, authentication);
        Object value = request.getAttribute(CorrelationIdFilter.ATTRIBUTE_NAME);
        UUID correlationId = value instanceof UUID id ? id : UUID.randomUUID();
        alerts.acknowledge(actorContext.organisationId(authentication), examId, eventId,
                actorContext.userId(authentication), correlationId);
        return ResponseEntity.noContent().build();
    }

    private void requireAccess(UUID examId, JwtAuthenticationToken authentication) {
        boolean proctorOrAdmin = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_PROCTOR")
                        || authority.getAuthority().equals("ROLE_ADMIN") || "ROLE_UNIVERSITY_ADMIN".equals(authority.getAuthority()) || "ROLE_MULTI_UNIVERSITY_ADMIN".equals(authority.getAuthority()) || "ROLE_PLATFORM_SUPER_ADMIN".equals(authority.getAuthority()) || "ROLE_EXAM_CONTROLLER".equals(authority.getAuthority())
                        || authority.getAuthority().equals("ROLE_SUPER_ADMIN"));
        if (!proctorOrAdmin) {
            examinations.get(actorContext.organisationId(authentication), examId,
                    actorContext.userId(authentication), false);
        }
    }
}
