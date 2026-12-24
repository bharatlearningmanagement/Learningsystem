package com.lms.exam.controller.questionbank;

import com.lms.exam.service.questionbank.QuestionBankService;
import com.lms.exam.application.ActorContext;
import com.lms.exam.bean.request.questionbank.QuestionRequests.QuestionRequest;
import com.lms.exam.domain.QuestionDifficulty;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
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
@RequestMapping("/api/v1/question-bank")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'DEPARTMENT', 'DEPARTMENT_ADMIN', 'EXAMINER', 'EVALUATOR', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
public class QuestionBankController {
    private final QuestionBankService questions;
    private final ActorContext actor;

    public QuestionBankController(QuestionBankService questions, ActorContext actor) {
        this.questions = questions;
        this.actor = actor;
    }

    @PostMapping("/questions")
    public ResponseEntity<QuestionBankService.Version> create(@Valid @RequestBody QuestionRequest request,
            JwtAuthenticationToken authentication) {
        UUID organisationId = actor.organisationId(authentication);
        UUID userId = actor.userId(authentication);
        validateSubject(request);
        var version = request.subjectId() != null
                ? questions.create(organisationId, userId, request.subjectId(), request.difficulty(),
                        request.questionType(), request.text(), options(request))
                : questions.createWithSubjectName(organisationId, userId, request.subjectName(), request.difficulty(),
                        request.questionType(), request.text(), options(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(version);
    }

    @PostMapping("/questions/{questionId}/versions")
    public ResponseEntity<QuestionBankService.Version> revise(@PathVariable UUID questionId,
            @Valid @RequestBody QuestionRequest request, JwtAuthenticationToken authentication) {
        UUID organisationId = actor.organisationId(authentication);
        UUID userId = actor.userId(authentication);
        validateSubject(request);
        var version = request.subjectId() != null
                ? questions.revise(organisationId, questionId, userId, request.subjectId(), request.difficulty(),
                        request.questionType(), request.text(), options(request))
                : questions.reviseWithSubjectName(organisationId, questionId, userId, request.subjectName(),
                        request.difficulty(), request.questionType(), request.text(), options(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(version);
    }

    @GetMapping("/versions/{versionId}")
    public QuestionBankService.Version get(@PathVariable UUID versionId, JwtAuthenticationToken authentication) {
        return questions.get(actor.organisationId(authentication), versionId);
    }

    public record PublishCommentRequest(@jakarta.validation.constraints.Size(max = 2000) String comment) {}

    @PostMapping("/versions/{versionId}/publish")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public QuestionBankService.Version publish(@PathVariable UUID versionId,
            @RequestBody(required = false) PublishCommentRequest req,
            JwtAuthenticationToken authentication) {
        return questions.publish(actor.organisationId(authentication), versionId, actor.userId(authentication),
                req == null ? null : req.comment());
    }

    @GetMapping("/versions")
    public List<QuestionBankService.SearchResult> search(
            @RequestParam(required = false) UUID subjectId,
            @RequestParam(required = false) String subjectName,
            @RequestParam(required = false) QuestionDifficulty difficulty,
            @RequestParam(required = false) String questionType,
            @RequestParam(defaultValue = "PUBLISHED") String status,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken authentication) {
        return questions.search(actor.organisationId(authentication), subjectId, subjectName, difficulty, questionType,
                status, page, size);
    }

    private void validateSubject(QuestionRequest request) {
        if ((request.subjectId() == null) == (request.subjectName() == null || request.subjectName().isBlank())) {
            throw com.lms.exam.application.ApiException.badRequest("Provide either a subject name or subject ID");
        }
    }

    private List<QuestionBankService.OptionInput> options(QuestionRequest request) {
        return request.options().stream()
                .map(option -> new QuestionBankService.OptionInput(option.text(), option.correct())).toList();
    }
}
