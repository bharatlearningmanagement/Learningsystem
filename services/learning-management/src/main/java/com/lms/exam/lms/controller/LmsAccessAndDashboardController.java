package com.lms.exam.lms.controller;

import com.lms.exam.lms.dto.LmsDtos.*;
import com.lms.exam.lms.entity.LmsAuditEvent;
import com.lms.exam.lms.entity.LmsNotification;
import com.lms.exam.lms.entity.LmsStudentAccess;
import com.lms.exam.lms.security.LmsActor;
import com.lms.exam.lms.service.EnrolmentAccessGateService;
import com.lms.exam.lms.service.LmsEngagementService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/lms")
public class LmsAccessAndDashboardController {
    private final EnrolmentAccessGateService accessGate;
    private final LmsEngagementService engagement;

    public LmsAccessAndDashboardController(EnrolmentAccessGateService accessGate, LmsEngagementService engagement) {
        this.accessGate = accessGate;
        this.engagement = engagement;
    }

    @GetMapping("/dashboard")
    public DashboardResponse dashboard(
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return engagement.dashboard(LmsActor.from(auth, tenantId));
    }

    @GetMapping("/access/me")
    public StudentAccessSummary myAccess(
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return accessGate.evaluateStudentAccess(LmsActor.from(auth, tenantId));
    }

    @GetMapping("/access")
    public Page<LmsStudentAccess> listAccess(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return accessGate.listAccessRecords(LmsActor.from(auth, tenantId), PaginationUtils.page(page, size));
    }

    @PostMapping("/access/sync")
    public ResponseEntity<LmsStudentAccess> activateOrSync(
            @Valid @RequestBody AccessActivationRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(accessGate.activateOrSync(LmsActor.from(auth, tenantId), req));
    }

    @PostMapping("/access/{id}/status")
    public LmsStudentAccess updateStatus(
            @PathVariable UUID id,
            @Valid @RequestBody AccessStatusRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return accessGate.updateAccessStatus(LmsActor.from(auth, tenantId), id, req);
    }

    @GetMapping("/notifications/me")
    public Page<LmsNotification> myNotifications(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return engagement.myNotifications(LmsActor.from(auth, tenantId), PaginationUtils.page(page, size));
    }

    @PostMapping("/notifications/{id}/read")
    public LmsNotification markRead(
            @PathVariable UUID id,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return engagement.markNotificationRead(LmsActor.from(auth, tenantId), id);
    }

    @PostMapping("/notifications/read-all")
    public java.util.Map<String, Integer> markAllRead(
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        int updated = engagement.markAllNotificationsRead(LmsActor.from(auth, tenantId));
        return java.util.Map.of("updated", updated);
    }

    @GetMapping("/audit")
    public Page<LmsAuditEvent> auditEvents(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "30") int size,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return engagement.listAuditEvents(LmsActor.from(auth, tenantId), PaginationUtils.page(page, size));
    }
}
