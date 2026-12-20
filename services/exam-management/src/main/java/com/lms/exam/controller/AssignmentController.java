package com.lms.exam.controller;

import com.lms.exam.api.mapper.AssignmentMapper;
import com.lms.exam.api.request.AssignmentRequest;
import com.lms.exam.api.response.AssignmentResponse;
import com.lms.exam.application.ActorContext;
import com.lms.exam.service.AssignmentService;
import com.lms.exam.entity.ExamAssignment;
import io.swagger.v3.oas.annotations.Operation;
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
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/exams/{examId}/assignments")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'EXAMINER')")
public class AssignmentController {
    private final AssignmentService service;
    private final AssignmentMapper mapper;
    private final ActorContext actorContext;

    public AssignmentController(AssignmentService service, AssignmentMapper mapper, ActorContext actorContext) {
        this.service = service;
        this.mapper = mapper;
        this.actorContext = actorContext;
    }

    @PostMapping
    @Operation(summary = "Assign an eligible candidate to an examination")
    public ResponseEntity<AssignmentResponse> assign(
            @PathVariable UUID examId, @Valid @RequestBody AssignmentRequest request,
            JwtAuthenticationToken authentication) {
        ExamAssignment assignment = service.assign(actorContext.organisationId(authentication), examId,
                actorContext.userId(authentication), isAdministrator(authentication),
                request.candidateId(), request.maxAttempts());
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(assignment));
    }

    @GetMapping
    @Operation(summary = "List examination candidate assignments")
    public List<AssignmentResponse> list(@PathVariable UUID examId, JwtAuthenticationToken authentication) {
        return service.list(actorContext.organisationId(authentication), examId,
                actorContext.userId(authentication), isAdministrator(authentication))
                .stream().map(mapper::toResponse).toList();
    }

    private boolean isAdministrator(JwtAuthenticationToken authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN")
                        || a.getAuthority().equals("ROLE_SUPER_ADMIN"));
    }
}
