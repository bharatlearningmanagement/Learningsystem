package com.lms.exam.controller;

import com.lms.exam.bean.response.AdminAttemptResponse;
import com.lms.exam.bean.response.AdminAttemptReviewResponse;
import com.lms.exam.application.ActorContext;
import com.lms.exam.application.ApiException;
import com.lms.exam.service.ExamAttemptReviewService;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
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
@RequestMapping("/api/v1/exams/{examId}/submitted-attempts")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
public class ExamAttemptReviewController {
    private final ExamAttemptReviewService reviews;
    private final ActorContext actor;

    public ExamAttemptReviewController(ExamAttemptReviewService reviews, ActorContext actor) {
        this.reviews = reviews;
        this.actor = actor;
    }

    @GetMapping
    @Operation(summary = "List submitted attempts for an examination")
    public Page<AdminAttemptResponse> list(@PathVariable UUID examId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            JwtAuthenticationToken authentication) {
        if (page < 0 || size < 1 || size > 100) {
            throw ApiException.badRequest("page must be >= 0 and size must be from 1 to 100");
        }
        return reviews.list(actor.organisationId(authentication), examId,
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "submittedAt", "id")));
    }

    @GetMapping("/{attemptId}")
    @Operation(summary = "Review a submitted attempt against its assigned paper version")
    public AdminAttemptReviewResponse review(@PathVariable UUID examId, @PathVariable UUID attemptId,
            JwtAuthenticationToken authentication) {
        return reviews.review(actor.organisationId(authentication), examId, attemptId,
                authentication.getToken().getTokenValue());
    }
}
