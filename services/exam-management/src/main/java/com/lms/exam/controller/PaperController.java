package com.lms.exam.controller;

import com.lms.exam.api.CorrelationIdFilter;
import com.lms.exam.api.mapper.PaperMapper;
import com.lms.exam.bean.request.PaperItemRequest;
import com.lms.exam.bean.request.AutoPaperSelectionRequest;
import com.lms.exam.bean.response.PaperItemResponse;
import com.lms.exam.bean.response.PaperSnapshotResponse;
import com.lms.exam.bean.response.PaperValidationResponse;
import com.lms.exam.application.ActorContext;
import com.lms.exam.service.PaperService;
import com.lms.exam.service.CandidateQuestionContentProvider;
import com.lms.exam.service.CandidateQuestionContentSanitizer;
import com.lms.exam.application.ApiException;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;
import com.lms.exam.domain.QuestionDifficulty;
import com.lms.exam.service.QuestionBankQuestionProvider;

@RestController
@RequestMapping("/api/v1/exams/{examId}")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'EXAMINER', 'EVALUATOR', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
public class PaperController {
    private final PaperService service;
    private final PaperMapper mapper;
    private final ActorContext actorContext;
    private final CandidateQuestionContentProvider questionContent;

    public PaperController(PaperService service, PaperMapper mapper, ActorContext actorContext,
            CandidateQuestionContentProvider questionContent) {
        this.service = service;
        this.mapper = mapper;
        this.actorContext = actorContext;
        this.questionContent = questionContent;
    }

    @PostMapping("/paper/snapshots")
    @Operation(summary = "Create a versioned draft question paper")
    public ResponseEntity<PaperSnapshotResponse> createSnapshot(
            @PathVariable UUID examId, JwtAuthenticationToken authentication) {
        var snapshot = service.createDraft(actorContext.organisationId(authentication), examId,
                actorContext.userId(authentication), isAdministrator(authentication));
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(snapshot));
    }

    @PostMapping("/paper/revisions")
    @Operation(summary = "Create a draft revision of the published paper")
    public ResponseEntity<PaperSnapshotResponse> createRevision(
            @PathVariable UUID examId, JwtAuthenticationToken authentication, HttpServletRequest request) {
        Object value = request.getAttribute(CorrelationIdFilter.ATTRIBUTE_NAME);
        UUID correlationId = value instanceof UUID id ? id : UUID.randomUUID();
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(service.createRevision(
                actorContext.organisationId(authentication), examId, actorContext.userId(authentication),
                isAdministrator(authentication), correlationId)));
    }

    @PostMapping("/paper/revisions/{snapshotId}/publish")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    @Operation(summary = "Publish a validated paper revision for new attempts")
    public PaperSnapshotResponse publishRevision(
            @PathVariable UUID examId, @PathVariable UUID snapshotId,
            JwtAuthenticationToken authentication, HttpServletRequest request) {
        Object value = request.getAttribute(CorrelationIdFilter.ATTRIBUTE_NAME);
        UUID correlationId = value instanceof UUID id ? id : UUID.randomUUID();
        return mapper.toResponse(service.publishRevision(actorContext.organisationId(authentication),
                examId, snapshotId, actorContext.userId(authentication), correlationId));
    }

    @DeleteMapping("/paper/revisions/{snapshotId}")
    @Operation(summary = "Discard a draft paper revision")
    public ResponseEntity<Void> discardRevision(@PathVariable UUID examId, @PathVariable UUID snapshotId,
            JwtAuthenticationToken authentication, HttpServletRequest request) {
        Object value = request.getAttribute(CorrelationIdFilter.ATTRIBUTE_NAME);
        UUID correlationId = value instanceof UUID id ? id : UUID.randomUUID();
        service.discardRevision(actorContext.organisationId(authentication), examId, snapshotId,
                actorContext.userId(authentication), isAdministrator(authentication), correlationId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/paper/snapshots")
    @Operation(summary = "List immutable and draft question paper versions")
    public List<PaperSnapshotResponse> listSnapshots(
            @PathVariable UUID examId, JwtAuthenticationToken authentication) {
        return service.listSnapshots(actorContext.organisationId(authentication), examId,
                        actorContext.userId(authentication), isAdministrator(authentication)).stream()
                .map(mapper::toResponse).toList();
    }

    @PostMapping("/paper/snapshots/{snapshotId}/items")
    @Operation(summary = "Add a question version to a draft paper")
    public ResponseEntity<PaperItemResponse> addItem(
            @PathVariable UUID examId, @PathVariable UUID snapshotId,
            @Valid @RequestBody PaperItemRequest request, JwtAuthenticationToken authentication) {
        var item = service.addItem(actorContext.organisationId(authentication), examId, snapshotId,
                actorContext.userId(authentication), isAdministrator(authentication), mapper.toCommand(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(item));
    }

    @DeleteMapping("/paper/snapshots/{snapshotId}/items/{itemId}")
    public ResponseEntity<Void> removeItem(
            @PathVariable UUID examId, @PathVariable UUID snapshotId, @PathVariable UUID itemId,
            JwtAuthenticationToken authentication) {
        service.removeItem(actorContext.organisationId(authentication), examId, snapshotId, itemId,
                actorContext.userId(authentication), isAdministrator(authentication));
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/paper/snapshots/{snapshotId}/preview")
    @Operation(summary = "Preview a paper without answer keys")
    public List<PaperItemResponse> preview(
            @PathVariable UUID examId, @PathVariable UUID snapshotId, JwtAuthenticationToken authentication) {
        return service.preview(actorContext.organisationId(authentication), examId, snapshotId,
                actorContext.userId(authentication), isAdministrator(authentication))
                .stream().map(mapper::toResponse).toList();
    }

    public record PaperQuestionContent(UUID questionVersionId, tools.jackson.databind.JsonNode content) {}

    @GetMapping("/paper/snapshots/{snapshotId}/questions/{questionVersionId}/content")
    @Operation(summary = "Read the content of a question assigned to this paper without answer keys")
    public PaperQuestionContent questionContent(@PathVariable UUID examId, @PathVariable UUID snapshotId,
            @PathVariable UUID questionVersionId, JwtAuthenticationToken authentication) {
        UUID organisationId = actorContext.organisationId(authentication);
        boolean assigned = service.preview(organisationId, examId, snapshotId, actorContext.userId(authentication),
                        isAdministrator(authentication)).stream()
                .anyMatch(item -> item.getQuestionVersionId().equals(questionVersionId));
        if (!assigned) throw ApiException.notFound("Paper question");
        var question = questionContent.fetch(organisationId, questionVersionId,
                authentication.getToken().getTokenValue());
        return new PaperQuestionContent(questionVersionId,
                CandidateQuestionContentSanitizer.sanitize(question.content()));
    }

    @PostMapping("/paper/snapshots/{snapshotId}/validate")
    @Operation(summary = "Validate a draft paper without publishing it")
    public PaperValidationResponse validateDraft(
            @PathVariable UUID examId, @PathVariable UUID snapshotId,
            JwtAuthenticationToken authentication) {
        return service.validateDraft(actorContext.organisationId(authentication), examId, snapshotId,
                actorContext.userId(authentication), isAdministrator(authentication));
    }

    @GetMapping("/paper/question-bank/search")
    @Operation(summary = "Search published Question Bank versions for paper assignment")
    public List<QuestionBankQuestionProvider.Question> searchQuestionBank(
            @PathVariable UUID examId,
            @org.springframework.web.bind.annotation.RequestParam(required = false) QuestionDifficulty difficulty,
            @org.springframework.web.bind.annotation.RequestParam(required = false) UUID categoryId,
            @org.springframework.web.bind.annotation.RequestParam(required = false) String questionType,
            @org.springframework.web.bind.annotation.RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken authentication) {
        return service.searchQuestionBank(actorContext.organisationId(authentication), examId,
                actorContext.userId(authentication), isAdministrator(authentication),
                new QuestionBankQuestionProvider.Filter(difficulty, categoryId, questionType, size),
                authentication.getToken().getTokenValue());
    }

    @PostMapping("/paper/snapshots/{snapshotId}/auto-select")
    @Operation(summary = "Select filtered Question Bank questions into a draft paper")
    public List<PaperItemResponse> autoSelect(
            @PathVariable UUID examId, @PathVariable UUID snapshotId,
            @Valid @RequestBody AutoPaperSelectionRequest request, JwtAuthenticationToken authentication) {
        return service.autoSelect(actorContext.organisationId(authentication), examId, snapshotId,
                        actorContext.userId(authentication), isAdministrator(authentication),
                        new PaperService.AutoPaperSelectionCommand(request.sectionId(), request.questionCount(),
                                request.difficulty(), request.questionCategoryId(), request.questionType(),
                                request.marks(), request.negativeMarks()),
                        authentication.getToken().getTokenValue())
                .stream().map(mapper::toResponse).toList();
    }

    @PostMapping("/publish")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    @Operation(summary = "Validate and publish an approved examination")
    public PaperSnapshotResponse publish(
            @PathVariable UUID examId, JwtAuthenticationToken authentication, HttpServletRequest request) {
        Object value = request.getAttribute(CorrelationIdFilter.ATTRIBUTE_NAME);
        UUID correlationId = value instanceof UUID id ? id : UUID.randomUUID();
        return mapper.toResponse(service.publish(actorContext.organisationId(authentication), examId,
                actorContext.userId(authentication), correlationId));
    }

    private boolean isAdministrator(JwtAuthenticationToken authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN") || "ROLE_UNIVERSITY_ADMIN".equals(a.getAuthority()) || "ROLE_MULTI_UNIVERSITY_ADMIN".equals(a.getAuthority()) || "ROLE_PLATFORM_SUPER_ADMIN".equals(a.getAuthority()) || "ROLE_EXAM_CONTROLLER".equals(a.getAuthority())
                        || a.getAuthority().equals("ROLE_SUPER_ADMIN"));
    }
}
