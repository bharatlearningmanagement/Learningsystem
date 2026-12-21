package com.lms.exam.proctoring.incidentmanagement;

import com.lms.exam.application.ActorContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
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
@RequestMapping("/api/v1/exams/{examId}/incidents")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
public class IncidentReviewController {
    private final IncidentService incidents;
    private final ActorContext actor;

    public IncidentReviewController(IncidentService incidents, ActorContext actor) {
        this.incidents = incidents;
        this.actor = actor;
    }

    public record ReviewRequest(@NotNull @Min(0) Long version,
            @NotNull @Pattern(regexp = "UNDER_REVIEW|NEEDS_MORE_INFORMATION|DISMISSED|RESOLVED") String status,
            @NotBlank @Size(max = 2000) String notes) {}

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
