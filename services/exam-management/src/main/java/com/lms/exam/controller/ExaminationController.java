package com.lms.exam.controller;

import com.lms.exam.api.CorrelationIdFilter;
import com.lms.exam.api.mapper.ExaminationMapper;
import com.lms.exam.api.request.CreateExamRequest;
import com.lms.exam.api.request.TransitionRequest;
import com.lms.exam.api.request.UpdateExamRequest;
import com.lms.exam.api.response.ExamResponse;
import jakarta.servlet.http.HttpServletRequest;
import com.lms.exam.application.ActorContext;
import com.lms.exam.service.ExaminationService;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.entity.Examination;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

import java.net.URI;
import java.util.Set;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/exams")
@Tag(name = "Examinations")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'EXAMINER')")
public class ExaminationController {
    private static final Set<String> SORTABLE_FIELDS = Set.of("createdAt", "updatedAt", "name", "code", "status");

    private final ExaminationService service;
    private final ExaminationMapper mapper;
    private final ActorContext actorContext;

    public ExaminationController(
            ExaminationService service, ExaminationMapper mapper, ActorContext actorContext) {
        this.service = service;
        this.mapper = mapper;
        this.actorContext = actorContext;
    }

    @PostMapping
    @Operation(summary = "Create a draft examination")
    public ResponseEntity<ExamResponse> create(
            @Valid @RequestBody CreateExamRequest request, JwtAuthenticationToken authentication) {
        Examination created = service.create(
                actorContext.organisationId(authentication), actorContext.userId(authentication),
                mapper.toCreateCommand(request));
        URI location = ServletUriComponentsBuilder.fromCurrentRequest()
                .path("/{id}").buildAndExpand(created.getId()).toUri();
        return ResponseEntity.created(location).body(mapper.toResponse(created));
    }

    @GetMapping
    @Operation(summary = "Search examinations in the authenticated organisation")
    public Page<ExamResponse> search(
            @RequestParam(required = false) ExamStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(defaultValue = "createdAt") String sort,
            @RequestParam(defaultValue = "DESC") Sort.Direction direction,
            JwtAuthenticationToken authentication) {
        if (page < 0 || size < 1 || size > 100) {
            throw com.lms.exam.application.ApiException.badRequest("page must be >= 0 and size must be from 1 to 100");
        }
        if (!SORTABLE_FIELDS.contains(sort)) {
            throw com.lms.exam.application.ApiException.badRequest("Unsupported sort field");
        }
        Pageable pageable = PageRequest.of(page, size, Sort.by(direction, sort));
        boolean administrator = isAdministrator(authentication);
        return service.search(actorContext.organisationId(authentication), actorContext.userId(authentication),
                administrator, status, pageable).map(mapper::toResponse);
    }

    @GetMapping("/{examId}")
    @Operation(summary = "Get examination details")
    public ExamResponse get(@PathVariable UUID examId, JwtAuthenticationToken authentication) {
        return mapper.toResponse(service.get(actorContext.organisationId(authentication), examId,
                actorContext.userId(authentication)));
    }

    @PutMapping("/{examId}")
    @Operation(summary = "Update a draft examination using optimistic concurrency")
    public ExamResponse update(
            @PathVariable UUID examId,
            @RequestHeader(HttpHeaders.IF_MATCH) long expectedVersion,
            @Valid @RequestBody UpdateExamRequest request,
            JwtAuthenticationToken authentication) {
        return mapper.toResponse(service.update(actorContext.organisationId(authentication), examId,
                actorContext.userId(authentication), expectedVersion, mapper.toUpdateCommand(request)));
    }

    @DeleteMapping("/{examId}")
    @Operation(summary = "Delete a draft examination without related records")
    public ResponseEntity<Void> delete(@PathVariable UUID examId, JwtAuthenticationToken authentication) {
        service.delete(actorContext.organisationId(authentication), examId, actorContext.userId(authentication),
                isAdministrator(authentication));
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{examId}/submit-review")
    @Operation(summary = "Submit a draft examination for review")
    public ExamResponse submitReview(
            @PathVariable UUID examId, @Valid @RequestBody(required = false) TransitionRequest request,
            JwtAuthenticationToken authentication, HttpServletRequest servletRequest) {
        return transition(examId, ExamStatus.READY_FOR_REVIEW, request, authentication, servletRequest, false);
    }

    @PostMapping("/{examId}/approve")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    @Operation(summary = "Approve an examination submitted for review")
    public ExamResponse approve(
            @PathVariable UUID examId, @Valid @RequestBody(required = false) TransitionRequest request,
            JwtAuthenticationToken authentication, HttpServletRequest servletRequest) {
        return transition(examId, ExamStatus.APPROVED, request, authentication, servletRequest, true);
    }

    @PostMapping("/{examId}/close")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    @Operation(summary = "Close a published examination")
    public ExamResponse close(
            @PathVariable UUID examId, @Valid @RequestBody(required = false) TransitionRequest request,
            JwtAuthenticationToken authentication, HttpServletRequest servletRequest) {
        return transition(examId, ExamStatus.CLOSED, request, authentication, servletRequest, true);
    }

    @PostMapping("/{examId}/cancel")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
    @Operation(summary = "Cancel a published examination")
    public ExamResponse cancel(
            @PathVariable UUID examId, @Valid @RequestBody(required = false) TransitionRequest request,
            JwtAuthenticationToken authentication, HttpServletRequest servletRequest) {
        return transition(examId, ExamStatus.CANCELLED, request, authentication, servletRequest, true);
    }

    private ExamResponse transition(
            UUID examId, ExamStatus target, TransitionRequest request,
            JwtAuthenticationToken authentication, HttpServletRequest servletRequest,
            boolean administratorRequired) {
        Object value = servletRequest.getAttribute(CorrelationIdFilter.ATTRIBUTE_NAME);
        UUID correlationId = value instanceof UUID id ? id : UUID.randomUUID();
        return mapper.toResponse(service.transition(actorContext.organisationId(authentication), examId,
                actorContext.userId(authentication), correlationId,
                administratorRequired || isAdministrator(authentication),
                target, request == null ? null : request.reason()));
    }

    private boolean isAdministrator(JwtAuthenticationToken authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN")
                        || authority.getAuthority().equals("ROLE_SUPER_ADMIN"));
    }
}
