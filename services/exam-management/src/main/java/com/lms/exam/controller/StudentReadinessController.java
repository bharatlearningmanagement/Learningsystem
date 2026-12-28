package com.lms.exam.controller;

import com.lms.exam.application.ActorContext;
import com.lms.exam.service.ExaminationReadinessService;
import com.lms.exam.service.ExaminationReadinessService.CheckStatus;
import com.lms.exam.service.ExaminationReadinessService.ExamReadinessResult;
import com.lms.exam.service.ExaminationReadinessService.ReadinessCheck;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Server-authoritative Student Examination Readiness Gate endpoint.
 * Reuses ExaminationReadinessService without duplicating business logic.
 */
@RestController
@RequestMapping("/api/v1/student/examinations/{examId}")
@PreAuthorize("hasAnyRole('CANDIDATE', 'STUDENT')")
public class StudentReadinessController {
    private final ExaminationReadinessService readiness;
    private final ActorContext actor;

    public StudentReadinessController(ExaminationReadinessService readiness, ActorContext actor) {
        this.readiness = readiness;
        this.actor = actor;
    }

    public record StudentReadinessCheck(
            String code,
            String name,
            String status,
            boolean mandatory,
            String message,
            String requiredAction
    ) {}

    public record StudentReadinessResponse(
            UUID examId,
            String overallStatus,
            boolean canStart,
            boolean canResume,
            List<StudentReadinessCheck> checks,
            List<String> blockingReasons,
            List<String> nextActions
    ) {}

    @GetMapping("/readiness")
    public StudentReadinessResponse getReadiness(@PathVariable UUID examId, JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        UUID candidateId = actor.userId(auth);
        ExamReadinessResult result = readiness.validateExamStartReadiness(orgId, examId, candidateId);

        List<StudentReadinessCheck> checks = new ArrayList<>();
        List<String> blockingReasons = new ArrayList<>();
        List<String> nextActions = new ArrayList<>();

        for (ReadinessCheck check : result.checks()) {
            String status = switch (check.status()) {
                case PASSED -> "PASSED";
                case FAILED -> "FAILED";
                case WARNING -> "PENDING";
                case NOT_APPLICABLE -> "NOT_REQUIRED";
            };
            boolean mandatory = check.status() != CheckStatus.NOT_APPLICABLE
                    && check.status() != CheckStatus.WARNING;
            checks.add(new StudentReadinessCheck(
                    check.code(),
                    check.name(),
                    status,
                    mandatory,
                    check.message(),
                    check.requiredAction()
            ));
            if (check.status() == CheckStatus.FAILED) {
                blockingReasons.add(check.message());
                if (check.requiredAction() != null && !check.requiredAction().isBlank()) {
                    nextActions.add(check.requiredAction());
                }
            }
        }

        boolean canStart = result.ready();
        return new StudentReadinessResponse(
                examId,
                canStart ? "READY" : "NOT_READY",
                canStart,
                canStart,
                checks,
                blockingReasons,
                nextActions
        );
    }
}
