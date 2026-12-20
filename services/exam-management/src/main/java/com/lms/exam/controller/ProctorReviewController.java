package com.lms.exam.controller;

import com.lms.exam.api.response.ProctorEventResponse;
import com.lms.exam.application.ActorContext;
import com.lms.exam.application.ApiException;
import com.lms.exam.service.CandidateAttemptService;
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
@PreAuthorize("hasAnyRole('PROCTOR', 'EXAMINER', 'ADMIN', 'SUPER_ADMIN')")
public class ProctorReviewController {
    private final CandidateAttemptService attempts;
    private final ActorContext actorContext;

    public ProctorReviewController(CandidateAttemptService attempts, ActorContext actorContext) {
        this.attempts = attempts;
        this.actorContext = actorContext;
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
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "occurredAt"));
        return attempts.reviewProctorEvents(actorContext.organisationId(authentication), examId, pageable);
    }
}
