package com.lms.exam.controller.proctoring.livemonitoring;

import com.lms.exam.service.proctoring.livemonitoring.MonitoringHeartbeatService;

import com.lms.exam.application.ActorContext;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/candidate/exams/attempts/{attemptId}/monitoring")
@PreAuthorize("hasRole('CANDIDATE')")
public class CandidateHeartbeatController {
    private final MonitoringHeartbeatService monitoring;
    private final ActorContext actor;

    public CandidateHeartbeatController(MonitoringHeartbeatService monitoring, ActorContext actor) {
        this.monitoring = monitoring;
        this.actor = actor;
    }

    @PostMapping("/heartbeat")
    public MonitoringHeartbeatService.Session heartbeat(@PathVariable UUID attemptId,
            JwtAuthenticationToken authentication) {
        return monitoring.heartbeat(actor.organisationId(authentication), actor.userId(authentication), attemptId);
    }
}
