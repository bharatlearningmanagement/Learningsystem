package com.lms.exam.controller;

import com.lms.exam.bean.response.ProctorEventResponse;
import com.lms.exam.application.ActorContext;
import com.lms.exam.application.ApiException;
import com.lms.exam.service.CandidateAttemptService;
import com.lms.exam.service.ExaminationService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/exams/{examId}/proctor-events")
@PreAuthorize("hasAnyRole('PROCTOR', 'INVIGILATOR', 'EXAMINER', 'EVALUATOR', 'ADMIN', 'SUPER_ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
public class ProctorReviewController {
    private final CandidateAttemptService attempts;
    private final ActorContext actorContext;
    private final ExaminationService examinations;

    public ProctorReviewController(CandidateAttemptService attempts, ActorContext actorContext,
                                   ExaminationService examinations) {
        this.attempts = attempts;
        this.actorContext = actorContext;
        this.examinations = examinations;
    }

    @GetMapping
    public Page<ProctorEventResponse> list(
            @PathVariable UUID examId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken authentication) {
        if (page < 0 || size < 1 || size > 100) {
            throw ApiException.badRequest("page must be >= 0 and size must be from 1 to 100");
        }
        boolean proctorOrAdmin = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_PROCTOR")
                        || authority.getAuthority().equals("ROLE_ADMIN") || "ROLE_UNIVERSITY_ADMIN".equals(authority.getAuthority()) || "ROLE_MULTI_UNIVERSITY_ADMIN".equals(authority.getAuthority()) || "ROLE_PLATFORM_SUPER_ADMIN".equals(authority.getAuthority()) || "ROLE_EXAM_CONTROLLER".equals(authority.getAuthority())
                        || authority.getAuthority().equals("ROLE_SUPER_ADMIN"));
        if (!proctorOrAdmin) {
            examinations.get(actorContext.organisationId(authentication), examId,
                    actorContext.userId(authentication), false);
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "occurredAt"));
        return attempts.reviewProctorEvents(actorContext.organisationId(authentication), examId, pageable);
    }
}
