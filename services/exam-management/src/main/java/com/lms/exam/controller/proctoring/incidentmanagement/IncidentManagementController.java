package com.lms.exam.controller.proctoring.incidentmanagement;

import com.lms.exam.application.ActorContext;
import com.lms.exam.service.proctoring.incidentmanagement.IncidentManagementService;
import com.lms.exam.service.proctoring.incidentmanagement.IncidentService;
import java.util.List;
import java.util.UUID;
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

@RestController
@RequestMapping("/api/v1")
public class IncidentManagementController {
    private final IncidentManagementService management;
    private final ActorContext actor;

    public IncidentManagementController(IncidentManagementService management, ActorContext actor) {
        this.management = management;
        this.actor = actor;
    }

    @PostMapping("/exams/attempts/{attemptId}/incidents")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'PROCTOR', 'INVIGILATOR', 'EXAM_CONTROLLER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN')")
    public ResponseEntity<IncidentService.Incident> createManual(
            @PathVariable UUID attemptId,
            @RequestBody ManualIncidentRequest request,
            JwtAuthenticationToken auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(management.createManualIncident(
                actor.organisationId(auth), attemptId, actor.userId(auth),
                request.incidentType(), request.description()));
    }

    @PostMapping("/incidents/{incidentId}/evidence")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'PROCTOR', 'INVIGILATOR', 'EXAM_CONTROLLER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN')")
    public ResponseEntity<IncidentManagementService.IncidentEvidence> linkEvidence(
            @PathVariable UUID incidentId,
            @RequestBody LinkEvidenceRequest request,
            JwtAuthenticationToken auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(management.linkEvidence(
                actor.organisationId(auth), incidentId, request.evidenceId(), request.recordingId(),
                request.segmentStartMs(), request.segmentEndMs(), request.caption(), actor.userId(auth)));
    }

    @GetMapping("/incidents/{incidentId}/evidence")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'PROCTOR', 'INVIGILATOR', 'EXAM_CONTROLLER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN')")
    public List<IncidentManagementService.IncidentEvidence> listEvidence(
            @PathVariable UUID incidentId, JwtAuthenticationToken auth) {
        return management.listEvidence(actor.organisationId(auth), incidentId);
    }

    @PostMapping("/exams/{examId}/incidents/{incidentId}/decisions")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'EXAM_CONTROLLER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN')")
    public IncidentManagementService.ReviewDecision decide(
            @PathVariable UUID examId,
            @PathVariable UUID incidentId,
            @RequestBody DecisionRequest request,
            JwtAuthenticationToken auth) {
        return management.recordDecision(
                actor.organisationId(auth), examId, incidentId, actor.userId(auth),
                request.version(), request.decision(), request.policyReference(),
                request.evidenceSummary(), request.rationale());
    }

    @GetMapping("/exams/{examId}/incidents/{incidentId}/decisions")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'PROCTOR', 'INVIGILATOR', 'EXAM_CONTROLLER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN')")
    public List<IncidentManagementService.ReviewDecision> listDecisions(
            @PathVariable UUID examId,
            @PathVariable UUID incidentId,
            JwtAuthenticationToken auth) {
        return management.listDecisions(actor.organisationId(auth), examId, incidentId);
    }

    @PostMapping("/candidate/incidents/{incidentId}/appeals")
    @PreAuthorize("hasRole('CANDIDATE')")
    public ResponseEntity<IncidentManagementService.Appeal> submitAppeal(
            @PathVariable UUID incidentId,
            @RequestBody AppealRequest request,
            JwtAuthenticationToken auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(management.submitAppeal(
                actor.organisationId(auth), incidentId, actor.userId(auth), request.statement()));
    }

    @GetMapping("/incidents/{incidentId}/appeals")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'PROCTOR', 'INVIGILATOR', 'EXAM_CONTROLLER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN')")
    public List<IncidentManagementService.Appeal> listAppeals(
            @PathVariable UUID incidentId, JwtAuthenticationToken auth) {
        return management.listAppeals(actor.organisationId(auth), incidentId);
    }

    public record ManualIncidentRequest(String incidentType, String description) {}

    public record LinkEvidenceRequest(
            UUID evidenceId, UUID recordingId, Integer segmentStartMs, Integer segmentEndMs, String caption) {}

    public record DecisionRequest(
            long version, String decision, String policyReference, String evidenceSummary, String rationale) {}

    public record AppealRequest(String statement) {}
}
