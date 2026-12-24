package com.lms.exam.controller;

import com.lms.exam.application.ActorContext;
import com.lms.exam.service.WorkflowNotificationService;
import com.lms.exam.service.WorkflowNotificationService.NotificationView;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications")
@PreAuthorize("isAuthenticated()")
public class WorkflowNotificationController {
    private final WorkflowNotificationService notifications;
    private final ActorContext actor;

    public WorkflowNotificationController(WorkflowNotificationService notifications, ActorContext actor) {
        this.notifications = notifications;
        this.actor = actor;
    }

    @GetMapping
    public List<NotificationView> list(
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            JwtAuthenticationToken auth) {
        String role = auth.getToken().getClaimAsString("role");
        return notifications.listForUser(actor.organisationId(auth), actor.userId(auth), role, unreadOnly);
    }

    @PostMapping("/{notificationId}/read")
    public ResponseEntity<Void> markRead(@PathVariable UUID notificationId, JwtAuthenticationToken auth) {
        String role = auth.getToken().getClaimAsString("role");
        notifications.markRead(actor.organisationId(auth), notificationId, actor.userId(auth), role);
        return ResponseEntity.noContent().build();
    }
}
