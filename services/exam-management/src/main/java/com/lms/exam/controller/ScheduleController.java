package com.lms.exam.controller;

import com.lms.exam.api.mapper.ScheduleMapper;
import com.lms.exam.bean.request.ScheduleRequest;
import com.lms.exam.bean.response.ScheduleResponse;
import com.lms.exam.application.ActorContext;
import com.lms.exam.service.ScheduleService;
import com.lms.exam.entity.ExamSchedule;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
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
@RequestMapping("/api/v1/exams/{examId}/schedules")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'EXAMINER', 'EVALUATOR', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
public class ScheduleController {
    private final ScheduleService service;
    private final ScheduleMapper mapper;
    private final ActorContext actorContext;

    public ScheduleController(ScheduleService service, ScheduleMapper mapper, ActorContext actorContext) {
        this.service = service;
        this.mapper = mapper;
        this.actorContext = actorContext;
    }

    @PostMapping
    @Operation(summary = "Schedule an examination")
    public ResponseEntity<ScheduleResponse> create(
            @PathVariable UUID examId, @Valid @RequestBody ScheduleRequest request,
            JwtAuthenticationToken authentication) {
        ExamSchedule schedule = service.create(actorContext.organisationId(authentication), examId,
                actorContext.userId(authentication), isAdministrator(authentication), mapper.toCommand(request));
        return ResponseEntity.status(HttpStatus.CREATED).body(mapper.toResponse(schedule));
    }

    @GetMapping
    @Operation(summary = "List examination schedules")
    public List<ScheduleResponse> list(@PathVariable UUID examId, JwtAuthenticationToken authentication) {
        return service.list(actorContext.organisationId(authentication), examId,
                actorContext.userId(authentication), isAdministrator(authentication)).stream()
                .map(mapper::toResponse).toList();
    }

    @GetMapping("/{scheduleId}")
    @Operation(summary = "Get an examination schedule")
    public ScheduleResponse get(
            @PathVariable UUID examId, @PathVariable UUID scheduleId, JwtAuthenticationToken authentication) {
        return mapper.toResponse(service.get(actorContext.organisationId(authentication), examId, scheduleId,
                actorContext.userId(authentication), isAdministrator(authentication)));
    }

    @PutMapping("/{scheduleId}")
    @Operation(summary = "Update an upcoming schedule")
    public ScheduleResponse update(
            @PathVariable UUID examId, @PathVariable UUID scheduleId,
            @Valid @RequestBody ScheduleRequest request, JwtAuthenticationToken authentication) {
        return mapper.toResponse(service.update(actorContext.organisationId(authentication), examId, scheduleId,
                actorContext.userId(authentication), isAdministrator(authentication), mapper.toCommand(request)));
    }

    @PostMapping("/{scheduleId}/cancel")
    public ScheduleResponse cancel(
            @PathVariable UUID examId, @PathVariable UUID scheduleId, JwtAuthenticationToken authentication) {
        return mapper.toResponse(service.cancel(actorContext.organisationId(authentication), examId, scheduleId,
                actorContext.userId(authentication), isAdministrator(authentication)));
    }

    private boolean isAdministrator(JwtAuthenticationToken authentication) {
        return authentication.getAuthorities().stream()
                .anyMatch(a -> a.getAuthority().equals("ROLE_ADMIN") || "ROLE_UNIVERSITY_ADMIN".equals(a.getAuthority()) || "ROLE_MULTI_UNIVERSITY_ADMIN".equals(a.getAuthority()) || "ROLE_PLATFORM_SUPER_ADMIN".equals(a.getAuthority()) || "ROLE_EXAM_CONTROLLER".equals(a.getAuthority())
                        || a.getAuthority().equals("ROLE_SUPER_ADMIN"));
    }
}
