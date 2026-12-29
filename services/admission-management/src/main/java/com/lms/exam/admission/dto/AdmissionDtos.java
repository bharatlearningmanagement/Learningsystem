package com.lms.exam.admission.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

public final class AdmissionDtos {
    private AdmissionDtos() {}

    public record CreateApplicationRequest(
            UUID departmentId,
            UUID degreeId,
            @NotNull UUID programmeId,
            UUID specialisationId,
            @NotNull UUID academicSessionId,
            UUID consultantId,
            UUID teamLeaderId,
            @NotBlank @Size(max = 160) String fullName,
            @NotBlank @Email @Size(max = 180) String email,
            @NotBlank @Size(max = 30) String phone
    ) {}

    public record UpdateDetailsRequest(
            @NotNull Long version,
            @NotBlank @Size(max = 160) String fullName,
            LocalDate dateOfBirth,
            @Size(max = 30) String gender,
            @NotBlank @Email @Size(max = 180) String email,
            @NotBlank @Size(max = 30) String phone,
            String addressLine,
            @Size(max = 100) String city,
            @Size(max = 100) String state,
            @Size(max = 20) String postalCode,
            @Size(max = 120) String highestQualification,
            @Size(max = 180) String previousInstitution,
            @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal previousPercentage
    ) {}

    public record UploadDocumentRequest(
            @NotBlank @Size(max = 60) String documentType,
            @NotBlank @Size(max = 255) String fileName,
            @NotBlank @Size(max = 120) String contentType,
            @Positive long sizeBytes,
            @NotBlank @Size(max = 500) String objectKey
    ) {}

    public record ReviewDecisionRequest(
            @NotNull Long version,
            @NotBlank String decision,
            String comments
    ) {}

    public record DocumentResponse(
            UUID id,
            String documentType,
            String fileName,
            String contentType,
            long sizeBytes,
            String objectKey,
            boolean verified,
            UUID uploadedBy,
            Instant uploadedAt
    ) {}

    public record ApplicantResponse(
            UUID id,
            String fullName,
            LocalDate dateOfBirth,
            String gender,
            String email,
            String phone,
            String addressLine,
            String city,
            String state,
            String postalCode,
            String highestQualification,
            String previousInstitution,
            BigDecimal previousPercentage
    ) {}

    public record ApprovalHistoryResponse(
            UUID id,
            int fromStep,
            int toStep,
            String fromStatus,
            String toStatus,
            String action,
            UUID actorId,
            String actorRole,
            String comments,
            Instant occurredAt
    ) {}

    public record ApplicationSummaryResponse(
            UUID id,
            UUID universityId,
            UUID departmentId,
            UUID programmeId,
            UUID academicSessionId,
            String applicationRef,
            String enrollmentNumber,
            String applicantName,
            String applicantEmail,
            int currentStep,
            String status,
            int workflowVersion,
            boolean lockedForFeePayment,
            Instant submittedAt,
            Instant verifiedAt,
            long version,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record ApplicationDetailResponse(
            ApplicationSummaryResponse application,
            ApplicantResponse applicant,
            List<DocumentResponse> documents,
            List<ApprovalHistoryResponse> history
    ) {}

    public record DashboardSummaryResponse(
            long totalApplications,
            long drafts,
            long submittedToTeamLeader,
            long correctionRequested,
            long forwardedToConsultant,
            long forwardedToDepartment,
            long approvedLockedForFee,
            long rejected
    ) {}

    public record WorkflowStatusResponse(
            UUID applicationId,
            String workflowCode,
            int workflowVersion,
            int currentStep,
            int maxStep,
            String status,
            boolean editable,
            boolean terminal,
            boolean lockedForFeePayment,
            List<String> nextPermittedActions
    ) {}

    public record AuditEventResponse(
            UUID id,
            UUID applicationId,
            UUID actorId,
            String actorRole,
            String eventType,
            String previousState,
            String newState,
            String correlationId,
            String details,
            Instant occurredAt
    ) {}
}
