package com.lms.exam.lms.dto;

import jakarta.validation.constraints.*;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class LmsDtos {
    private LmsDtos() {}

    // ---- Access Gate & Dashboard ----
    public record AccessActivationRequest(
            @NotNull UUID studentId,
            @NotNull UUID enrolmentId,
            @NotBlank @Size(max = 80) String enrolmentCode,
            @Size(max = 80) String admissionRef,
            @NotNull UUID programmeStructureId,
            @NotNull UUID semesterId
    ) {}

    public record AccessStatusRequest(
            @NotBlank String accessStatus,
            @Size(max = 500) String holdReason
    ) {}

    public record StudentAccessSummary(
            boolean eligible,
            String reason,
            UUID universityId,
            UUID studentId,
            UUID enrolmentId,
            String enrolmentCode,
            String enrolmentStatus,
            String accessStatus,
            String holdReason,
            String programmeName,
            UUID programmeStructureId,
            UUID currentSemesterId,
            String currentSemesterName,
            List<SubjectSummary> mappedSubjects
    ) {}

    public record SubjectSummary(
            UUID subjectId,
            String subjectCode,
            String subjectName,
            String subjectType,
            Integer credits,
            boolean isMandatory
    ) {}

    public record DashboardResponse(
            String role,
            UUID universityId,
            StudentAccessSummary access,
            long approvedSlmCount,
            long publishedContentCount,
            long activeActivitiesCount,
            long publishedAssignmentsCount,
            long completedItemsCount,
            double overallProgressPct,
            long openSupportCount,
            long pendingApprovalsCount,
            long unreadNotificationsCount
    ) {}

    // ---- SLM ----
    public record CreateSlmRequest(
            @NotNull UUID programmeStructureId,
            @NotNull UUID semesterId,
            @NotNull UUID subjectId,
            @NotBlank @Size(max = 64) String slmCode,
            @NotBlank @Size(max = 240) String title,
            @Size(max = 4000) String description,
            @NotBlank String materialFormat,
            @Size(max = 40) String editionLabel
    ) {}

    public record SlmReviewRequest(
            @NotBlank String action,
            @Size(max = 1000) String remarks
    ) {}

    public record UpdateSlmRequest(
            @NotBlank @Size(max = 240) String title,
            @Size(max = 4000) String description,
            @NotBlank String materialFormat,
            @Size(max = 40) String editionLabel
    ) {}

    public record UpdateActivityRequest(
            @NotBlank @Size(max = 240) String title,
            @NotBlank String activityType,
            @NotBlank @Size(max = 6000) String instructions,
            boolean mandatory,
            Instant dueAt
    ) {}

    public record UpdateAssignmentRequest(
            @NotBlank @Size(max = 240) String title,
            @NotBlank @Size(max = 6000) String instructions,
            String assignmentType,
            @NotNull @DecimalMin("0.5") BigDecimal maxMarks,
            @DecimalMin("0") @DecimalMax("100") BigDecimal weightagePct,
            Instant dueAt,
            boolean allowLateSubmission,
            boolean allowResubmission,
            @Min(1) @Max(5) int maxAttempts
    ) {}

    public record CreateSlmDispatchRequest(
            @NotNull UUID slmId,
            @NotNull UUID studentId,
            UUID enrolmentId,
            @NotBlank @Size(max = 80) String enrolmentCode,
            @NotBlank String dispatchMode,
            @Size(max = 120) String trackingReference,
            @Size(max = 120) String courierName,
            @Size(max = 500) String dispatchAddress,
            @Size(max = 500) String remarks
    ) {}

    public record UpdateDispatchStatusRequest(
            @NotBlank String dispatchStatus,
            @Size(max = 120) String trackingReference,
            @Size(max = 120) String courierName,
            @Size(max = 500) String remarks
    ) {}

    // ---- E-Content ----
    public record CreateContentRequest(
            @NotNull UUID programmeStructureId,
            @NotNull UUID semesterId,
            @NotNull UUID subjectId,
            @Min(1) int unitNumber,
            @NotBlank @Size(max = 200) String unitTitle,
            @NotBlank @Size(max = 240) String title,
            @Size(max = 4000) String description,
            @NotBlank String resourceType,
            @Size(max = 1000) String externalUrl
    ) {}

    public record UpdateContentRequest(
            @Min(1) int unitNumber,
            @NotBlank @Size(max = 200) String unitTitle,
            @NotBlank @Size(max = 240) String title,
            @Size(max = 4000) String description,
            @Size(max = 1000) String externalUrl,
            @Size(max = 500) String changeNote
    ) {}

    // ---- Announcements ----
    public record CreateAnnouncementRequest(
            @NotBlank String scopeType,
            UUID programmeStructureId,
            UUID semesterId,
            UUID subjectId,
            @NotBlank @Size(max = 240) String title,
            @NotBlank @Size(max = 6000) String body,
            String priority,
            boolean pinned,
            Instant expiresAt
    ) {}

    // ---- Activities ----
    public record CreateActivityRequest(
            @NotNull UUID programmeStructureId,
            @NotNull UUID semesterId,
            @NotNull UUID subjectId,
            @NotBlank @Size(max = 240) String title,
            @NotBlank String activityType,
            @NotBlank @Size(max = 6000) String instructions,
            boolean mandatory,
            Instant dueAt
    ) {}

    public record CompleteItemRequest(
            @NotNull UUID programmeStructureId,
            @NotNull UUID semesterId,
            @NotNull UUID subjectId,
            @NotBlank String itemType,
            @NotNull UUID itemId,
            @Size(max = 1000) String reflectionNote
    ) {}

    // ---- Assignments & Submissions ----
    public record CreateAssignmentRequest(
            @NotNull UUID programmeStructureId,
            @NotNull UUID semesterId,
            @NotNull UUID subjectId,
            @NotBlank @Size(max = 240) String title,
            @NotBlank @Size(max = 6000) String instructions,
            String assignmentType,
            @NotNull @DecimalMin("0.5") BigDecimal maxMarks,
            @DecimalMin("0") @DecimalMax("100") BigDecimal weightagePct,
            Instant dueAt,
            boolean allowLateSubmission,
            boolean allowResubmission,
            @Min(1) @Max(5) int maxAttempts
    ) {}

    public record ReviewSubmissionRequest(
            @NotBlank String status,
            @DecimalMin("0") BigDecimal internalScore,
            @Size(max = 4000) String feedback
    ) {}

    // ---- Academic Support ----
    public record CreateSupportRequest(
            UUID subjectId,
            @NotBlank String category,
            @NotBlank @Size(max = 240) String subjectLine,
            @NotBlank @Size(max = 6000) String description,
            String priority
    ) {}

    public record SupportResponseRequest(
            @NotBlank @Size(max = 6000) String message
    ) {}

    public record UpdateSupportStatusRequest(
            @NotBlank String status,
            @Size(max = 1000) String resolutionSummary,
            UUID assignedTo
    ) {}

    // ---- Reporting & Cross-Service Internal Component Evidence ----
    public record SubjectProgressSummary(
            UUID subjectId,
            long totalItems,
            long completedItems,
            double progressPct
    ) {}

    public record LmsReportSummary(
            UUID universityId,
            long activeStudentAccessCount,
            long holdOrSuspendedAccessCount,
            long approvedSlmCount,
            long pendingSlmApprovalsCount,
            long dispatchedSlmCount,
            long acknowledgedSlmCount,
            long publishedContentCount,
            long publishedAssignmentsCount,
            long gradedSubmissionsCount,
            long pendingSubmissionsCount,
            long openSupportCount,
            long resolvedSupportCount,
            long totalCompletedLearningItems
    ) {}

    public record InternalComponentEvidence(
            UUID submissionId,
            UUID universityId,
            UUID assignmentId,
            String assignmentTitle,
            String assignmentType,
            UUID studentId,
            String enrolmentCode,
            UUID programmeStructureId,
            UUID semesterId,
            UUID subjectId,
            BigDecimal internalScore,
            BigDecimal maxMarks,
            BigDecimal weightagePct,
            Instant gradedAt,
            UUID gradedBy
    ) {}
}
