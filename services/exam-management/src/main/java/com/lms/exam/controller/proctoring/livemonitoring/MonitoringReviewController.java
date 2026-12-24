package com.lms.exam.controller.proctoring.livemonitoring;

import com.lms.exam.service.proctoring.livemonitoring.MonitoringHeartbeatService;

import com.lms.exam.application.ActorContext;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/exams/{examId}/monitoring/sessions")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER', 'PROCTOR', 'INVIGILATOR')")
public class MonitoringReviewController {
    private final MonitoringHeartbeatService monitoring;
    private final ActorContext actor;

    public MonitoringReviewController(MonitoringHeartbeatService monitoring, ActorContext actor) {
        this.monitoring = monitoring;
        this.actor = actor;
    }

    @GetMapping
    public List<MonitoringHeartbeatService.Session> list(@PathVariable UUID examId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken authentication) {
        return monitoring.list(actor.organisationId(authentication), examId, page, size);
    }

    @GetMapping("/{sessionId}/interruptions")
    public List<MonitoringHeartbeatService.Interruption> interruptions(@PathVariable UUID examId,
            @PathVariable UUID sessionId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size, JwtAuthenticationToken authentication) {
        return monitoring.interruptions(actor.organisationId(authentication), examId, sessionId, page, size);
    }
}
