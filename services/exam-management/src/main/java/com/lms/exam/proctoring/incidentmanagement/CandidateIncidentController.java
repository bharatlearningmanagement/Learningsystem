package com.lms.exam.proctoring.incidentmanagement;

import com.lms.exam.application.ActorContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/candidate/exams/attempts/{attemptId}/incidents")
@PreAuthorize("hasRole('CANDIDATE')")
public class CandidateIncidentController {
    private final IncidentService incidents;
    private final ActorContext actor;

    public CandidateIncidentController(IncidentService incidents, ActorContext actor) {
        this.incidents = incidents;
        this.actor = actor;
    }

    public record ReportRequest(@NotBlank @Size(max = 2000) String description) {}

    @PostMapping
    public ResponseEntity<IncidentService.Incident> report(@PathVariable UUID attemptId,
            @Valid @RequestBody ReportRequest request, JwtAuthenticationToken authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(incidents.report(
                actor.organisationId(authentication), actor.userId(authentication), attemptId, request.description()));
    }
}
