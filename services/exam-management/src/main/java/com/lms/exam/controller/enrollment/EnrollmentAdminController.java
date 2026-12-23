package com.lms.exam.controller.enrollment;

import com.lms.exam.service.enrollment.EnrollmentService;
import com.lms.exam.application.ActorContext;
import com.lms.exam.bean.request.enrollment.EnrollmentRequests.ReviewRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/enrollments")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
public class EnrollmentAdminController {
    private final EnrollmentService service;
    private final ActorContext actor;

    public EnrollmentAdminController(EnrollmentService service, ActorContext actor) {
        this.service = service;
        this.actor = actor;
    }

    @GetMapping("/pending")
    public List<EnrollmentService.Application> pending(@RequestParam(required = false) UUID studentId,
            @RequestParam(required = false) @Size(max = 50) String enrollmentNumber,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken authentication) {
        return service.pending(actor.organisationId(authentication), studentId, enrollmentNumber, page, size);
    }

    @GetMapping("/{id}")
    public EnrollmentService.Application get(@PathVariable UUID id, JwtAuthenticationToken authentication) {
        return service.get(actor.organisationId(authentication), id, null);
    }

    @GetMapping("/{id}/history")
    public List<EnrollmentService.History> history(@PathVariable UUID id, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size, JwtAuthenticationToken authentication) {
        return service.history(actor.organisationId(authentication), id, null, page, size);
    }

    @PostMapping("/{id}/{action:review|approve|reject|suspend|revoke}")
    public EnrollmentService.Application review(@PathVariable UUID id, @PathVariable String action,
            @Valid @RequestBody ReviewRequest request, JwtAuthenticationToken authentication) {
        return service.review(actor.organisationId(authentication), id, actor.userId(authentication),
                request.version(), action.toUpperCase(java.util.Locale.ROOT), request.remarks());
    }
}
