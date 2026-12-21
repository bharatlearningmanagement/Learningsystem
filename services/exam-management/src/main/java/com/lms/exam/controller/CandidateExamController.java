package com.lms.exam.controller;

import com.lms.exam.bean.response.CandidateExamResponse;
import com.lms.exam.bean.response.CandidatePaperResponse;
import com.lms.exam.bean.response.CandidateAttemptResponse;
import com.lms.exam.bean.response.ProctorEventResponse;
import com.lms.exam.bean.request.ProctorEventRequest;
import com.lms.exam.bean.request.SaveAttemptAnswerRequest;
import com.lms.exam.bean.request.MarkForReviewRequest;
import com.lms.exam.application.ActorContext;
import com.lms.exam.service.CandidateAttemptService;
import com.lms.exam.service.CandidateExamService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.domain.Pageable;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/candidate/exams")
@PreAuthorize("hasRole('CANDIDATE')")
public class CandidateExamController {
    private final CandidateExamService service;
    private final CandidateAttemptService attempts;
    private final ActorContext actorContext;

    public CandidateExamController(
            CandidateExamService service, CandidateAttemptService attempts, ActorContext actorContext) {
        this.service = service;
        this.attempts = attempts;
        this.actorContext = actorContext;
    }

    @GetMapping
    public List<CandidateExamResponse> listAssignedExams(JwtAuthenticationToken authentication) {
        return service.listAssignedExams(actorContext.userId(authentication));
    }

    @GetMapping("/{examId}/paper")
    public CandidatePaperResponse getAssignedPaper(
            @PathVariable UUID examId, JwtAuthenticationToken authentication) {
        return service.getAssignedPaper(actorContext.userId(authentication), examId,
                authentication.getToken().getTokenValue());
    }

    @PostMapping("/{examId}/attempts")
    public CandidateAttemptResponse startAttempt(
            @PathVariable UUID examId, JwtAuthenticationToken authentication) {
        return attempts.start(actorContext.userId(authentication), examId,
                authentication.getToken().getTokenValue());
    }

    @PutMapping("/attempts/{attemptId}/answers/{questionVersionId}")
    public CandidateAttemptResponse saveAnswer(
            @PathVariable UUID attemptId, @PathVariable UUID questionVersionId,
            @Valid @RequestBody SaveAttemptAnswerRequest request, JwtAuthenticationToken authentication) {
        return attempts.saveAnswer(actorContext.userId(authentication), attemptId,
                questionVersionId, request.answer());
    }

    @PutMapping("/attempts/{attemptId}/questions/{questionVersionId}/navigation")
    public CandidateAttemptResponse navigate(
            @PathVariable UUID attemptId, @PathVariable UUID questionVersionId,
            JwtAuthenticationToken authentication) {
        return attempts.navigate(actorContext.userId(authentication), attemptId, questionVersionId);
    }

    @PutMapping("/attempts/{attemptId}/questions/{questionVersionId}/review")
    public CandidateAttemptResponse markForReview(
            @PathVariable UUID attemptId, @PathVariable UUID questionVersionId,
            @Valid @RequestBody MarkForReviewRequest request, JwtAuthenticationToken authentication) {
        return attempts.markForReview(actorContext.userId(authentication), attemptId,
                questionVersionId, request.marked());
    }

    @PostMapping("/attempts/{attemptId}/submit")
    public CandidateAttemptResponse submitAttempt(
            @PathVariable UUID attemptId, JwtAuthenticationToken authentication) {
        return attempts.submit(actorContext.userId(authentication), attemptId,
                authentication.getToken().getTokenValue());
    }

    @GetMapping("/attempts/{attemptId}")
    public CandidateAttemptResponse getAttempt(
            @PathVariable UUID attemptId, JwtAuthenticationToken authentication) {
        return attempts.get(actorContext.userId(authentication), attemptId);
    }

    @GetMapping("/attempts")
    public org.springframework.data.domain.Page<CandidateAttemptResponse> listAttempts(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            JwtAuthenticationToken authentication) {
        if (page < 0 || size < 1 || size > 100) {
            throw com.lms.exam.application.ApiException.badRequest(
                    "page must be >= 0 and size must be from 1 to 100");
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "startedAt"));
        return attempts.list(actorContext.userId(authentication), pageable);
    }

    @PostMapping("/attempts/{attemptId}/proctor-events")
    public ProctorEventResponse recordProctorEvent(
            @PathVariable UUID attemptId, @Valid @RequestBody ProctorEventRequest request,
            JwtAuthenticationToken authentication) {
        return attempts.recordProctorEvent(actorContext.userId(authentication), attemptId,
                request.eventType(), request.occurredAt(), request.metadata());
    }
}
