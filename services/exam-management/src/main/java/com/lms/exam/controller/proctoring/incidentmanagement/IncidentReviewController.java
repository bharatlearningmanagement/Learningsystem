package com.lms.exam.controller.proctoring.incidentmanagement;

import com.lms.exam.service.proctoring.incidentmanagement.IncidentService;
import com.lms.exam.application.ActorContext;
import com.lms.exam.bean.request.proctoring.incidentmanagement.IncidentRequests.ReviewRequest;
import jakarta.validation.Valid;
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
@RequestMapping("/api/v1/exams/{examId}/incidents")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER', 'PROCTOR', 'INVIGILATOR')")
public class IncidentReviewController {
    private final IncidentService incidents;
    private final ActorContext actor;

    public IncidentReviewController(IncidentService incidents, ActorContext actor) {
        this.incidents = incidents;
        this.actor = actor;
    }

    @GetMapping
    public List<IncidentService.Incident> list(@PathVariable UUID examId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken authentication) {
        return incidents.list(actor.organisationId(authentication), examId, page, size);
    }

    @GetMapping("/{incidentId}/history")
    public List<IncidentService.History> history(@PathVariable UUID examId, @PathVariable UUID incidentId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken authentication) {
        return incidents.history(actor.organisationId(authentication), examId, incidentId, page, size);
    }

    @PostMapping("/{incidentId}/review")
    public IncidentService.Incident review(@PathVariable UUID examId, @PathVariable UUID incidentId,
            @Valid @RequestBody ReviewRequest request, JwtAuthenticationToken authentication) {
        return incidents.review(actor.organisationId(authentication), examId, incidentId,
                actor.userId(authentication), request.version(), request.status(), request.notes());
    }
}
