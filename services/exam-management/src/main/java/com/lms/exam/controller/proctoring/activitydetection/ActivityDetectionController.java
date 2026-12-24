package com.lms.exam.controller.proctoring.activitydetection;

import com.lms.exam.application.ActorContext;
import com.lms.exam.service.proctoring.activitydetection.ActivityDetectionService;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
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
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class ActivityDetectionController {
    private final ActivityDetectionService detections;
    private final ActorContext actor;

    public ActivityDetectionController(ActivityDetectionService detections, ActorContext actor) {
        this.detections = detections;
        this.actor = actor;
    }

    @PostMapping("/monitoring/sessions/{sessionId}/observations")
    @PreAuthorize("hasAnyRole('CANDIDATE', 'ADMIN', 'SUPER_ADMIN', 'PROCTOR', 'INVIGILATOR', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<ActivityDetectionService.DetectionResult> record(
            @PathVariable UUID sessionId,
            @RequestBody ObservationRequest request,
            JwtAuthenticationToken auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(detections.recordObservation(
                actor.organisationId(auth), sessionId, request.attemptId(), request.eventType(),
                request.providerName(), request.confidence(), request.thresholdApplied(), request.metadata()));
    }

    @GetMapping("/exams/attempts/{attemptId}/observations")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'PROCTOR', 'INVIGILATOR', 'EXAM_CONTROLLER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN')")
    public List<ActivityDetectionService.DetectionResult> listByAttempt(
            @PathVariable UUID attemptId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken auth) {
        return detections.listByAttempt(actor.organisationId(auth), attemptId, page, size);
    }

    public record ObservationRequest(
            UUID attemptId,
            ActivityDetectionService.ObservableEventType eventType,
            String providerName,
            BigDecimal confidence,
            BigDecimal thresholdApplied,
            Map<String, Object> metadata) {}
}
