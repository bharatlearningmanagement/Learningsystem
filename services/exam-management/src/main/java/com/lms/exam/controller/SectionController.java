package com.lms.exam.controller;

import com.lms.exam.api.mapper.SectionMapper;
import com.lms.exam.bean.request.SectionOrderRequest;
import com.lms.exam.bean.request.SectionRequest;
import com.lms.exam.bean.response.SectionResponse;
import com.lms.exam.application.ActorContext;
import com.lms.exam.service.SectionService;
import com.lms.exam.entity.ExamSection;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/exams/{examId}/sections")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'EXAMINER', 'EVALUATOR', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
public class SectionController {
    private final SectionService service;
    private final SectionMapper mapper;
    private final ActorContext actorContext;

    public SectionController(SectionService service, SectionMapper mapper, ActorContext actorContext) {
        this.service = service;
        this.mapper = mapper;
        this.actorContext = actorContext;
    }

    @PostMapping
    @Operation(summary = "Create a section for a draft examination")
    public ResponseEntity<SectionResponse> create(
            @PathVariable UUID examId, @Valid @RequestBody SectionRequest request,
            JwtAuthenticationToken authentication) {
        ExamSection section = service.create(actorContext.organisationId(authentication), examId,
                actorContext.userId(authentication), isAdministrator(authentication), mapper.toCommand(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(response(service.summary(
                actorContext.organisationId(authentication), examId, section.getId(),
                actorContext.userId(authentication), isAdministrator(authentication))));
    }

    @GetMapping
    @Operation(summary = "List examination sections in sequence order")
    public List<SectionResponse> list(@PathVariable UUID examId, JwtAuthenticationToken authentication) {
        return service.summaries(actorContext.organisationId(authentication), examId,
                        actorContext.userId(authentication), isAdministrator(authentication)).stream()
                .map(this::response).toList();
    }

    @GetMapping("/{sectionId}")
    public SectionResponse get(
            @PathVariable UUID examId, @PathVariable UUID sectionId, JwtAuthenticationToken authentication) {
        return response(service.summary(actorContext.organisationId(authentication), examId, sectionId,
                actorContext.userId(authentication), isAdministrator(authentication)));
    }

    @PutMapping("/{sectionId}")
    @Operation(summary = "Update a section in a draft examination")
    public SectionResponse update(
            @PathVariable UUID examId, @PathVariable UUID sectionId,
            @Valid @RequestBody SectionRequest request, JwtAuthenticationToken authentication) {
        service.update(actorContext.organisationId(authentication), examId, sectionId,
                actorContext.userId(authentication), isAdministrator(authentication), mapper.toCommand(request));
        return response(service.summary(actorContext.organisationId(authentication), examId, sectionId,
                actorContext.userId(authentication), isAdministrator(authentication)));
    }

    @DeleteMapping("/{sectionId}")
    public ResponseEntity<Void> delete(
            @PathVariable UUID examId, @PathVariable UUID sectionId, JwtAuthenticationToken authentication) {
        service.delete(actorContext.organisationId(authentication), examId, sectionId,
                actorContext.userId(authentication), isAdministrator(authentication));
        return ResponseEntity.noContent().build();
    }

    @PutMapping("/order")
    @Operation(summary = "Set the sequence of all sections")
    public ResponseEntity<Void> reorder(
            @PathVariable UUID examId, @Valid @RequestBody SectionOrderRequest request,
            JwtAuthenticationToken authentication) {
        service.reorder(actorContext.organisationId(authentication), examId, actorContext.userId(authentication),
                isAdministrator(authentication), request.sectionIds());
        return ResponseEntity.noContent().build();
    }

    private boolean isAdministrator(JwtAuthenticationToken authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN") || "ROLE_UNIVERSITY_ADMIN".equals(a.getAuthority()) || "ROLE_MULTI_UNIVERSITY_ADMIN".equals(a.getAuthority()) || "ROLE_PLATFORM_SUPER_ADMIN".equals(a.getAuthority()) || "ROLE_EXAM_CONTROLLER".equals(a.getAuthority())
                        || a.getAuthority().equals("ROLE_SUPER_ADMIN"));
    }

    private SectionResponse response(SectionService.SectionSummary summary) {
        var section = summary.section();
        return new SectionResponse(section.getId(), section.getExamId(), section.getName(), section.getDescription(),
                section.getSequence(), section.getDurationMinutes(), section.isNegativeMarking(),
                summary.questionCount(), summary.totalMarks());
    }
}
