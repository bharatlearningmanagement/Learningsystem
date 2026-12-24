package com.lms.exam.config;

import jakarta.annotation.PostConstruct;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.util.List;

/**
 * Typed dynamic configuration properties for EMUMS.
 * Security-critical invariants (such as selfApprovalAllowed = false) are enforced at startup
 * and cannot be overridden to an insecure value.
 */
@Component
@Validated
@ConfigurationProperties(prefix = "emums")
public class EmumsProperties {

    @Valid
    @NotNull
    private ExaminationConfig examination = new ExaminationConfig();

    @Valid
    @NotNull
    private ApprovalConfig approval = new ApprovalConfig();

    @Valid
    @NotNull
    private ProctoringConfig proctoring = new ProctoringConfig();

    @PostConstruct
    public void validateSecurityInvariants() {
        if (examination.isSelfApprovalAllowed()) {
            throw new IllegalStateException(
                    "Security invariant violated: emums.examination.self-approval-allowed must always be false");
        }
        if (approval.isSelfApprovalAllowed()) {
            throw new IllegalStateException(
                    "Security invariant violated: emums.approval.self-approval-allowed must always be false");
        }
    }

    public ExaminationConfig getExamination() { return examination; }
    public void setExamination(ExaminationConfig examination) { this.examination = examination; }
    public ApprovalConfig getApproval() { return approval; }
    public void setApproval(ApprovalConfig approval) { this.approval = approval; }
    public ProctoringConfig getProctoring() { return proctoring; }
    public void setProctoring(ProctoringConfig proctoring) { this.proctoring = proctoring; }

    public static class ExaminationConfig {
        private boolean approvalRequired = true;
        private boolean selfApprovalAllowed = false;
        @Valid
        private CreationConfig creation = new CreationConfig();
        @Valid
        private ValidationConfig validation = new ValidationConfig();

        public boolean isApprovalRequired() { return approvalRequired; }
        public void setApprovalRequired(boolean approvalRequired) { this.approvalRequired = approvalRequired; }
        public boolean isSelfApprovalAllowed() { return selfApprovalAllowed; }
        public void setSelfApprovalAllowed(boolean selfApprovalAllowed) { this.selfApprovalAllowed = selfApprovalAllowed; }
        public CreationConfig getCreation() { return creation; }
        public void setCreation(CreationConfig creation) { this.creation = creation; }
        public ValidationConfig getValidation() { return validation; }
        public void setValidation(ValidationConfig validation) { this.validation = validation; }
    }

    public static class CreationConfig {
        private boolean requireAcademicSession = true;
        private boolean requireProgramme = true;
        private boolean requireSemester = true;
        private boolean requireSubject = true;
        private boolean requireBlueprint = true;
        private boolean requireQuestionPaperForPublication = true;

        public boolean isRequireAcademicSession() { return requireAcademicSession; }
        public void setRequireAcademicSession(boolean v) { this.requireAcademicSession = v; }
        public boolean isRequireProgramme() { return requireProgramme; }
        public void setRequireProgramme(boolean v) { this.requireProgramme = v; }
        public boolean isRequireSemester() { return requireSemester; }
        public void setRequireSemester(boolean v) { this.requireSemester = v; }
        public boolean isRequireSubject() { return requireSubject; }
        public void setRequireSubject(boolean v) { this.requireSubject = v; }
        public boolean isRequireBlueprint() { return requireBlueprint; }
        public void setRequireBlueprint(boolean v) { this.requireBlueprint = v; }
        public boolean isRequireQuestionPaperForPublication() { return requireQuestionPaperForPublication; }
        public void setRequireQuestionPaperForPublication(boolean v) { this.requireQuestionPaperForPublication = v; }
    }

    public static class ValidationConfig {
        private boolean validateMarks = true;
        private boolean validateDuration = true;
        private boolean validateEligibility = true;
        private boolean preventDuplicates = true;

        public boolean isValidateMarks() { return validateMarks; }
        public void setValidateMarks(boolean v) { this.validateMarks = v; }
        public boolean isValidateDuration() { return validateDuration; }
        public void setValidateDuration(boolean v) { this.validateDuration = v; }
        public boolean isValidateEligibility() { return validateEligibility; }
        public void setValidateEligibility(boolean v) { this.validateEligibility = v; }
        public boolean isPreventDuplicates() { return preventDuplicates; }
        public void setPreventDuplicates(boolean v) { this.preventDuplicates = v; }
    }

    public static class ApprovalConfig {
        private boolean enabled = true;
        private boolean selfApprovalAllowed = false;
        private boolean rejectionReasonRequired = true;
        private boolean auditEnabled = true;
        private List<String> hierarchy = List.of(
                "FACULTY", "HOD", "DEPARTMENT_ADMIN", "DEAN",
                "EXAM_CONTROLLER", "DEPUTY_CONTROLLER",
                "UNIVERSITY_ADMIN", "PLATFORM_SUPER_ADMIN");

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public boolean isSelfApprovalAllowed() { return selfApprovalAllowed; }
        public void setSelfApprovalAllowed(boolean selfApprovalAllowed) { this.selfApprovalAllowed = selfApprovalAllowed; }
        public boolean isRejectionReasonRequired() { return rejectionReasonRequired; }
        public void setRejectionReasonRequired(boolean rejectionReasonRequired) { this.rejectionReasonRequired = rejectionReasonRequired; }
        public boolean isAuditEnabled() { return auditEnabled; }
        public void setAuditEnabled(boolean auditEnabled) { this.auditEnabled = auditEnabled; }
        public List<String> getHierarchy() { return hierarchy; }
        public void setHierarchy(List<String> hierarchy) { this.hierarchy = hierarchy; }
    }

    public static class ProctoringConfig {
        private boolean roomInspectionEnabled = true;
        private boolean admitCardVerificationEnabled = true;
        private boolean liveMonitoringEnabled = true;
        private boolean screenSharingEnabled = true;
        private boolean recordingEnabled = true;

        public boolean isRoomInspectionEnabled() { return roomInspectionEnabled; }
        public void setRoomInspectionEnabled(boolean v) { this.roomInspectionEnabled = v; }
        public boolean isAdmitCardVerificationEnabled() { return admitCardVerificationEnabled; }
        public void setAdmitCardVerificationEnabled(boolean v) { this.admitCardVerificationEnabled = v; }
        public boolean isLiveMonitoringEnabled() { return liveMonitoringEnabled; }
        public void setLiveMonitoringEnabled(boolean v) { this.liveMonitoringEnabled = v; }
        public boolean isScreenSharingEnabled() { return screenSharingEnabled; }
        public void setScreenSharingEnabled(boolean v) { this.screenSharingEnabled = v; }
        public boolean isRecordingEnabled() { return recordingEnabled; }
        public void setRecordingEnabled(boolean v) { this.recordingEnabled = v; }
    }
}
