package com.lms.exam.controller;

import com.lms.exam.application.ActorContext;
import com.lms.exam.service.ExaminationReadinessService;
import com.lms.exam.service.ExaminationReadinessService.ExamReadinessResult;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/exams/{examId}/readiness")
public class ExaminationReadinessController {
    private final ExaminationReadinessService readiness;
    private final ActorContext actor;

    public ExaminationReadinessController(ExaminationReadinessService readiness, ActorContext actor) {
        this.readiness = readiness;
        this.actor = actor;
    }

    @GetMapping("/approval")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER', 'DEPARTMENT_ADMIN', 'DEPARTMENT', 'EXAMINER', 'EVALUATOR', 'FACULTY')")
    public ExamReadinessResult approval(@PathVariable UUID examId, JwtAuthenticationToken auth) {
        return readiness.validateApprovalReadiness(actor.organisationId(auth), examId);
    }

    @GetMapping("/publication")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER', 'DEPARTMENT_ADMIN', 'DEPARTMENT', 'EXAMINER', 'EVALUATOR', 'FACULTY')")
    public ExamReadinessResult publication(@PathVariable UUID examId, JwtAuthenticationToken auth) {
        return readiness.validatePublicationReadiness(actor.organisationId(auth), examId);
    }

    @GetMapping("/start")
    @PreAuthorize("isAuthenticated()")
    public ExamReadinessResult start(@PathVariable UUID examId, JwtAuthenticationToken auth) {
        String role = auth.getToken().getClaimAsString("role");
        UUID candidateId = ("STUDENT".equals(role) || "CANDIDATE".equals(role)) ? actor.userId(auth) : null;
        return readiness.validateExamStartReadiness(actor.organisationId(auth), examId, candidateId);
    }
}
