package com.lms.exam.admission.service;

import com.lms.exam.admission.document.AdmissionDocumentStorageService;
import com.lms.exam.admission.dto.AdmissionDtos.*;
import com.lms.exam.admission.entity.*;
import com.lms.exam.admission.exception.AdmissionApiException;
import com.lms.exam.admission.integration.AcademicMasterClient;
import com.lms.exam.admission.integration.RoleManagementClient;
import com.lms.exam.admission.notification.AdmissionNotificationService;
import com.lms.exam.admission.repository.*;
import com.lms.exam.admission.security.AdmissionActor;
import com.lms.exam.admission.workflow.AdmissionWorkflowEngine;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.Year;
import java.util.*;

@Service
@Transactional
public class AdmissionService {

    private final AdmissionApplicationRepository applications;
    private final AdmissionApplicantRepository applicants;
    private final AdmissionDocumentRepository documents;
    private final AdmissionVerificationRepository verifications;
    private final AdmissionApprovalHistoryRepository history;
    private final AdmissionAuditEventRepository audits;
    private final AdmissionWorkflowEngine workflow;
    private final AcademicMasterClient academicMasterClient;
    private final RoleManagementClient roleManagementClient;
    private final AdmissionDocumentStorageService documentStorage;
    private final AdmissionNotificationService notificationService;
    private final long maxDocBytes;
    private final Set<String> allowedExtensions;
    private final String applicationRefPrefix;
    private final String workflowCode;
    private final String enrollmentPrefix;

    @Autowired
    public AdmissionService(
            AdmissionApplicationRepository applications,
            AdmissionApplicantRepository applicants,
            AdmissionDocumentRepository documents,
            AdmissionVerificationRepository verifications,
            AdmissionApprovalHistoryRepository history,
            AdmissionAuditEventRepository audits,
            AdmissionWorkflowEngine workflow,
            AcademicMasterClient academicMasterClient,
            RoleManagementClient roleManagementClient,
            AdmissionDocumentStorageService documentStorage,
            AdmissionNotificationService notificationService,
            @Value("${app.admission.max-document-size-bytes}") long maxDocBytes,
            @Value("${app.admission.allowed-document-extensions}") String allowedExtCsv,
            @Value("${app.admission.application-ref-prefix}") String applicationRefPrefix,
            @Value("${app.admission.workflow-code}") String workflowCode,
            @Value("${app.admission.enrollment-prefix}") String enrollmentPrefix) {
        this.applications = applications;
        this.applicants = applicants;
        this.documents = documents;
        this.verifications = verifications;
        this.history = history;
        this.audits = audits;
        this.workflow = workflow;
        this.academicMasterClient = academicMasterClient;
        this.roleManagementClient = roleManagementClient;
        this.documentStorage = documentStorage;
        this.notificationService = notificationService;
        this.maxDocBytes = maxDocBytes;
        this.allowedExtensions = Set.of(allowedExtCsv.toLowerCase(Locale.ROOT).split(","));
        this.applicationRefPrefix = applicationRefPrefix;
        this.workflowCode = workflowCode;
        this.enrollmentPrefix = enrollmentPrefix;
    }

    /** Step 1: Vendor / Executive ONLY creates a new application (DRAFT).
     *  Hierarchy (consultantId, teamLeaderId, vendorId) is strictly derived server-side from role-management. */
    public ApplicationDetailResponse createApplication(
            AdmissionActor actor, CreateApplicationRequest req, String bearerToken, String correlationId) {
        if (!actor.isVendor()) {
            throw AdmissionApiException.forbidden("Only VENDOR users may create new admission applications (Step 1)");
        }
        UUID uniId = requireTenant(actor);
        var chain = roleManagementClient.resolveHierarchyChain(bearerToken, uniId);
        if (chain == null || !chain.active() || chain.teamLeaderId() == null || chain.consultantId() == null) {
            throw AdmissionApiException.forbidden("Vendor must be active and linked to a Team Leader and Consultant in role-management before creating applications");
        }
        academicMasterClient.validateReferences(
                uniId, req.departmentId(), req.degreeId(), req.programmeId(),
                req.specialisationId(), req.academicSessionId(), bearerToken);

        Instant now = Instant.now();
        UUID appId = UUID.randomUUID();
        String ref = applicationRefPrefix + "-" + Year.now().getValue() + "-" + appId.toString().substring(0, 8).toUpperCase(Locale.ROOT);

        AdmissionApplication app = new AdmissionApplication();
        app.setId(appId);
        app.setUniversityId(uniId);
        app.setDepartmentId(req.departmentId());
        app.setDegreeId(req.degreeId());
        app.setProgrammeId(req.programmeId());
        app.setSpecialisationId(req.specialisationId());
        app.setAcademicSessionId(req.academicSessionId());
        app.setApplicationRef(ref);
        // Never trust client-supplied consultantId / teamLeaderId — derive strictly from server hierarchy
        app.setConsultantId(chain.consultantId());
        app.setTeamLeaderId(chain.teamLeaderId());
        app.setVendorId(actor.userId());
        app.setCurrentStep(1);
        app.setStatus(AdmissionWorkflowEngine.DRAFT);
        app.setWorkflowVersion(1);
        app.setLockedForFeePayment(false);
        app.setCreatedAt(now);
        app.setCreatedBy(actor.userId());
        app.setUpdatedAt(now);
        app.setUpdatedBy(actor.userId());
        applications.save(app);

        AdmissionApplicant applicant = new AdmissionApplicant();
        applicant.setId(UUID.randomUUID());
        applicant.setApplicationId(appId);
        applicant.setUniversityId(uniId);
        applicant.setFullName(req.fullName().trim());
        applicant.setEmail(req.email().trim().toLowerCase(Locale.ROOT));
        applicant.setPhone(req.phone().trim());
        applicant.setCreatedAt(now);
        applicant.setUpdatedAt(now);
        applicants.save(applicant);

        recordHistory(app, 0, 1, "NONE", AdmissionWorkflowEngine.DRAFT, "CREATE_APPLICATION", actor, "Application created");
        recordAudit(app, actor, "APPLICATION_CREATED", null, AdmissionWorkflowEngine.DRAFT, correlationId, "ref=" + ref);

        return toDetail(app, applicant);
    }

    /** Step 2: Fill / Update student details (DRAFT or CORRECTION_REQUESTED). */
    public ApplicationDetailResponse updateDetails(
            AdmissionActor actor, UUID appId, UpdateDetailsRequest req, String correlationId) {
        AdmissionApplication app = loadAndAuthorize(actor, appId);
        ensureVendorOrAdmin(actor, app);
        if (!workflow.isEditable(app.getStatus())) {
            throw AdmissionApiException.conflict("Application details can only be edited in DRAFT or CORRECTION_REQUESTED state");
        }
        checkVersion(app, req.version());

        AdmissionApplicant applicant = applicants.findByApplicationIdAndUniversityId(app.getId(), app.getUniversityId())
                .orElseThrow(() -> AdmissionApiException.notFound("Applicant record not found"));

        applicant.setFullName(req.fullName().trim());
        applicant.setDateOfBirth(req.dateOfBirth());
        applicant.setGender(req.gender());
        applicant.setEmail(req.email().trim().toLowerCase(Locale.ROOT));
        applicant.setPhone(req.phone().trim());
        applicant.setAddressLine(req.addressLine());
        applicant.setCity(req.city());
        applicant.setState(req.state());
        applicant.setPostalCode(req.postalCode());
        applicant.setHighestQualification(req.highestQualification());
        applicant.setPreviousInstitution(req.previousInstitution());
        applicant.setPreviousPercentage(req.previousPercentage());
        applicant.setUpdatedAt(Instant.now());
        applicants.save(applicant);

        if (app.getCurrentStep() < 2) {
            app.setCurrentStep(2);
        }
        app.setUpdatedAt(Instant.now());
        app.setUpdatedBy(actor.userId());
        applications.save(app);

        recordAudit(app, actor, "STUDENT_DETAILS_UPDATED", app.getStatus(), app.getStatus(), correlationId, "Step 2 details updated");
        return toDetail(app, applicant);
    }

    /** Step 3 (Multipart): Store real document bytes + DB metadata with rollback on DB failure.
     *  Permitted for owning Vendor/Dept (DRAFT/CORRECTION_REQUESTED) and Consultant (Step 6). */
    public DocumentResponse uploadDocumentMultipart(
            AdmissionActor actor, UUID appId, String documentType,
            String fileName, String contentType, byte[] content, String correlationId) {
        AdmissionApplication app = loadAndAuthorize(actor, appId);
        boolean consultantStep6 = actor.isConsultant()
                && AdmissionWorkflowEngine.FORWARDED_TO_CONSULTANT.equals(app.getStatus());
        if (!consultantStep6) {
            ensureVendorOrAdmin(actor, app);
            if (!workflow.isEditable(app.getStatus())) {
                throw AdmissionApiException.conflict("Documents can only be uploaded in DRAFT, CORRECTION_REQUESTED, or Step 6 Consultant Review");
            }
        }
        String safeFileName = (fileName == null || fileName.isBlank()) ? "document.pdf" : fileName.trim();
        String safeContentType = (contentType == null || contentType.isBlank()) ? "application/octet-stream" : contentType.trim();
        String normalizedType = documentType.trim().toUpperCase(Locale.ROOT);
        String objectKey = documentStorage.buildTenantObjectKey(
                app.getUniversityId(), app.getId(), normalizedType, safeFileName, content.length);

        documentStorage.storeBytes(objectKey, content);
        try {
            AdmissionDocument doc = new AdmissionDocument();
            doc.setId(UUID.randomUUID());
            doc.setApplicationId(app.getId());
            doc.setUniversityId(app.getUniversityId());
            doc.setDocumentType(normalizedType);
            doc.setFileName(safeFileName);
            doc.setContentType(safeContentType);
            doc.setSizeBytes(content.length);
            doc.setObjectKey(objectKey);
            doc.setVerified(false);
            doc.setUploadedBy(actor.userId());
            doc.setUploadedAt(Instant.now());
            documents.save(doc);

            if (app.getCurrentStep() < 3) {
                app.setCurrentStep(3);
                app.setUpdatedAt(Instant.now());
                app.setUpdatedBy(actor.userId());
                applications.save(app);
            }
            recordAudit(app, actor, "DOCUMENT_UPLOADED_BINARY", app.getStatus(), app.getStatus(), correlationId,
                    normalizedType + ":" + safeFileName + " (" + content.length + " bytes)");
            return toDocResponse(doc);
        } catch (RuntimeException ex) {
            documentStorage.deleteQuietly(objectKey);
            throw ex;
        }
    }

    @Transactional(readOnly = true)
    public StoredDocumentPayload downloadDocument(AdmissionActor actor, UUID appId, UUID docId) {
        AdmissionApplication app = loadAndAuthorize(actor, appId);
        AdmissionDocument doc = documents.findByIdAndApplicationIdAndUniversityId(docId, app.getId(), app.getUniversityId())
                .orElseThrow(() -> AdmissionApiException.notFound("Document not found for this application"));
        byte[] bytes = documentStorage.readBytes(doc.getObjectKey());
        return new StoredDocumentPayload(doc.getFileName(), doc.getContentType(), bytes);
    }

    /** Verify (or unverify) an individual document with strict self-verification prevention. */
    public DocumentResponse verifyDocument(
            AdmissionActor actor, UUID appId, UUID docId, boolean verified, String correlationId) {
        if (!actor.isTeamLeader() && !actor.isConsultant() && !actor.isDepartmentVerifier()) {
            throw AdmissionApiException.forbidden("Only Team Leader, Consultant, or Department Verifier can verify documents");
        }
        AdmissionApplication app = loadAndAuthorize(actor, appId);
        if (workflow.isTerminal(app.getStatus())) {
            throw AdmissionApiException.conflict("Cannot modify document verification on a terminal application");
        }
        AdmissionDocument doc = documents.findByIdAndApplicationIdAndUniversityId(docId, app.getId(), app.getUniversityId())
                .orElseThrow(() -> AdmissionApiException.notFound("Document not found for this application"));
        if (verified && actor.userId().equals(doc.getUploadedBy())) {
            throw AdmissionApiException.forbidden("You cannot verify a document that you uploaded");
        }
        doc.setVerified(verified);
        doc.setVerifiedBy(verified ? actor.userId() : null);
        doc.setVerifiedAt(verified ? Instant.now() : null);
        documents.save(doc);

        recordAudit(app, actor, verified ? "DOCUMENT_VERIFIED" : "DOCUMENT_UNVERIFIED",
                app.getStatus(), app.getStatus(), correlationId,
                doc.getDocumentType() + ":" + doc.getFileName());
        return toDocResponse(doc);
    }

    /** Delete an unverified document while editable (or by uploading Consultant during Step 6). */
    public void deleteDocument(AdmissionActor actor, UUID appId, UUID docId, String correlationId) {
        AdmissionApplication app = loadAndAuthorize(actor, appId);
        AdmissionDocument doc = documents.findByIdAndApplicationIdAndUniversityId(docId, app.getId(), app.getUniversityId())
                .orElseThrow(() -> AdmissionApiException.notFound("Document not found for this application"));
        boolean consultantOwnStep6 = actor.isConsultant()
                && AdmissionWorkflowEngine.FORWARDED_TO_CONSULTANT.equals(app.getStatus())
                && actor.userId().equals(doc.getUploadedBy());
        if (!consultantOwnStep6) {
            ensureVendorOrAdmin(actor, app);
            if (!workflow.isEditable(app.getStatus())) {
                throw AdmissionApiException.conflict("Documents can only be deleted in DRAFT or CORRECTION_REQUESTED state");
            }
        }
        if (doc.isVerified()) {
            throw AdmissionApiException.conflict("Verified documents cannot be deleted");
        }
        String objectKey = doc.getObjectKey();
        String details = doc.getDocumentType() + ":" + doc.getFileName();
        documents.delete(doc);
        documentStorage.deleteQuietly(objectKey);
        recordAudit(app, actor, "DOCUMENT_DELETED", app.getStatus(), app.getStatus(), correlationId, details);
    }

    public record StoredDocumentPayload(String fileName, String contentType, byte[] content) {}

    /** Step 3: Register uploaded document metadata (object stored in MinIO — no binaries in DB). */
    public DocumentResponse uploadDocument(
            AdmissionActor actor, UUID appId, UploadDocumentRequest req, String correlationId) {
        AdmissionApplication app = loadAndAuthorize(actor, appId);
        ensureVendorOrAdmin(actor, app);
        if (!workflow.isEditable(app.getStatus())) {
            throw AdmissionApiException.conflict("Documents can only be uploaded in DRAFT or CORRECTION_REQUESTED state");
        }
        if (req.sizeBytes() <= 0 || req.sizeBytes() > maxDocBytes) {
            throw AdmissionApiException.badRequest("Document size must be between 1 and " + maxDocBytes + " bytes");
        }
        String ext = extensionOf(req.fileName());
        if (!allowedExtensions.contains(ext)) {
            throw AdmissionApiException.badRequest("Unsupported document file type '." + ext + "'. Allowed: " + allowedExtensions);
        }

        AdmissionDocument doc = new AdmissionDocument();
        doc.setId(UUID.randomUUID());
        doc.setApplicationId(app.getId());
        doc.setUniversityId(app.getUniversityId());
        doc.setDocumentType(req.documentType().trim().toUpperCase(Locale.ROOT));
        doc.setFileName(req.fileName().trim());
        doc.setContentType(req.contentType().trim());
        doc.setSizeBytes(req.sizeBytes());
        doc.setObjectKey(req.objectKey().trim());
        doc.setVerified(false);
        doc.setUploadedBy(actor.userId());
        doc.setUploadedAt(Instant.now());
        documents.save(doc);

        if (app.getCurrentStep() < 3) {
            app.setCurrentStep(3);
            app.setUpdatedAt(Instant.now());
            app.setUpdatedBy(actor.userId());
            applications.save(app);
        }

        recordAudit(app, actor, "DOCUMENT_UPLOADED", app.getStatus(), app.getStatus(), correlationId,
                doc.getDocumentType() + ":" + doc.getFileName());
        return toDocResponse(doc);
    }

    /** Step 4: Submit application to Team Leader for review. */
    public ApplicationDetailResponse submitApplication(AdmissionActor actor, UUID appId, long version, String correlationId) {
        AdmissionApplication app = loadAndAuthorize(actor, appId);
        ensureVendorOrAdmin(actor, app);
        checkVersion(app, version);

        workflow.validateTransition(app.getStatus(), AdmissionWorkflowEngine.SUBMITTED_TO_TL);

        AdmissionApplicant applicant = applicants.findByApplicationIdAndUniversityId(app.getId(), app.getUniversityId())
                .orElseThrow(() -> AdmissionApiException.notFound("Applicant record not found"));
        if (applicant.getFullName() == null || applicant.getFullName().isBlank()
                || applicant.getEmail() == null || applicant.getEmail().isBlank()
                || applicant.getPhone() == null || applicant.getPhone().isBlank()) {
            throw AdmissionApiException.badRequest("Personal and contact details are mandatory before submitting");
        }
        if (documents.countByApplicationIdAndUniversityId(app.getId(), app.getUniversityId()) == 0) {
            throw AdmissionApiException.badRequest("At least one required document must be uploaded before submitting");
        }

        String fromStatus = app.getStatus();
        int fromStep = app.getCurrentStep();
        app.setStatus(AdmissionWorkflowEngine.SUBMITTED_TO_TL);
        app.setCurrentStep(5);
        app.setSubmittedAt(Instant.now());
        app.setUpdatedAt(Instant.now());
        app.setUpdatedBy(actor.userId());
        applications.save(app);

        recordHistory(app, fromStep, 5, fromStatus, app.getStatus(), "SUBMIT_TO_TL", actor, "Submitted for Team Leader review");
        recordAudit(app, actor, "APPLICATION_SUBMITTED", fromStatus, app.getStatus(), correlationId, "Step 4 submitted");
        notificationService.emit("APPLICATION_SUBMITTED", app.getUniversityId(), app.getId(), app.getApplicationRef(),
                "TEAMLEADER", "Application submitted for Team Leader review", correlationId);
        return toDetail(app, applicant);
    }

    /** Step 5: Team Leader Review ONLY — ask for correction OR forward to Consultant (no stage skipping). */
    public ApplicationDetailResponse teamLeaderReview(
            AdmissionActor actor, UUID appId, ReviewDecisionRequest req, String correlationId) {
        if (!actor.isTeamLeader()) {
            throw AdmissionApiException.forbidden("Only the assigned Team Leader may perform Step 5 review");
        }
        AdmissionApplication app = loadAndAuthorize(actor, appId);
        checkVersion(app, req.version());

        String decision = req.decision().trim().toUpperCase(Locale.ROOT);
        String targetStatus = switch (decision) {
            case "FORWARD", "FORWARD_TO_CONSULTANT" -> AdmissionWorkflowEngine.FORWARDED_TO_CONSULTANT;
            case "CORRECTION", "REQUEST_CORRECTION" -> AdmissionWorkflowEngine.CORRECTION_REQUESTED;
            default -> throw AdmissionApiException.badRequest("Invalid Team Leader decision: " + decision);
        };
        if (AdmissionWorkflowEngine.CORRECTION_REQUESTED.equals(targetStatus)
                && (req.comments() == null || req.comments().isBlank())) {
            throw AdmissionApiException.badRequest("Correction comments are required");
        }

        workflow.validateTransition(app.getStatus(), targetStatus);
        String fromStatus = app.getStatus();
        int fromStep = app.getCurrentStep();
        int toStep = workflow.stepForStatus(targetStatus);
        app.setStatus(targetStatus);
        app.setCurrentStep(toStep);
        app.setUpdatedAt(Instant.now());
        app.setUpdatedBy(actor.userId());
        applications.save(app);

        recordVerification(app, 5, actor, decision, req.comments());
        recordHistory(app, fromStep, toStep, fromStatus, targetStatus, "TL_" + decision, actor, req.comments());
        recordAudit(app, actor, "TEAM_LEADER_REVIEW", fromStatus, targetStatus, correlationId, req.comments());
        return getDetail(actor, app.getId());
    }

    /** Step 6: Consultant Review ONLY — verify details/eligibility & forward to Department (no stage skipping). */
    public ApplicationDetailResponse consultantReview(
            AdmissionActor actor, UUID appId, ReviewDecisionRequest req, String correlationId) {
        if (!actor.isConsultant()) {
            throw AdmissionApiException.forbidden("Only the assigned Consultant may perform Step 6 review");
        }
        AdmissionApplication app = loadAndAuthorize(actor, appId);
        checkVersion(app, req.version());

        String decision = req.decision().trim().toUpperCase(Locale.ROOT);
        String targetStatus = switch (decision) {
            case "FORWARD", "FORWARD_TO_DEPARTMENT" -> AdmissionWorkflowEngine.FORWARDED_TO_DEPARTMENT;
            case "CORRECTION", "REQUEST_CORRECTION" -> AdmissionWorkflowEngine.CORRECTION_REQUESTED;
            default -> throw AdmissionApiException.badRequest("Invalid Consultant decision: " + decision);
        };
        if (AdmissionWorkflowEngine.CORRECTION_REQUESTED.equals(targetStatus)
                && (req.comments() == null || req.comments().isBlank())) {
            throw AdmissionApiException.badRequest("Correction comments are required");
        }

        workflow.validateTransition(app.getStatus(), targetStatus);
        String fromStatus = app.getStatus();
        int fromStep = app.getCurrentStep();
        int toStep = workflow.stepForStatus(targetStatus);
        app.setStatus(targetStatus);
        app.setCurrentStep(toStep);
        app.setUpdatedAt(Instant.now());
        app.setUpdatedBy(actor.userId());
        applications.save(app);

        recordVerification(app, 6, actor, decision, req.comments());
        recordHistory(app, fromStep, toStep, fromStatus, targetStatus, "CONSULTANT_" + decision, actor, req.comments());
        recordAudit(app, actor, "CONSULTANT_REVIEW", fromStatus, targetStatus, correlationId, req.comments());
        return getDetail(actor, app.getId());
    }

    /**
     * Step 7: Department Verification (IIMT - CDOE) — FINAL STEP IN THIS SERVICE BOUNDARY.
     * - APPROVE: Assigns unique Enrollment No. and locks student record for fee payment.
     * - REJECT: Records mandatory rejection reason.
     * Does NOT trigger fee deduction, student enrolment, LMS activation, or exam eligibility.
     */
    public ApplicationDetailResponse departmentVerify(
            AdmissionActor actor, UUID appId, ReviewDecisionRequest req, String correlationId) {
        if (!actor.isDepartmentVerifier()) {
            throw AdmissionApiException.forbidden("Only Department Verification authority can execute Step 7");
        }
        AdmissionApplication app = loadAndAuthorize(actor, appId);
        checkVersion(app, req.version());

        String decision = req.decision().trim().toUpperCase(Locale.ROOT);
        String targetStatus = switch (decision) {
            case "APPROVE" -> AdmissionWorkflowEngine.DEPT_APPROVED_LOCKED_FOR_FEE;
            case "REJECT" -> AdmissionWorkflowEngine.DEPT_REJECTED;
            default -> throw AdmissionApiException.badRequest("Invalid Department Verification decision: " + decision + ". Allowed: APPROVE, REJECT");
        };
        if (AdmissionWorkflowEngine.DEPT_REJECTED.equals(targetStatus)
                && (req.comments() == null || req.comments().isBlank())) {
            throw AdmissionApiException.badRequest("Rejection reason is mandatory for Department Verification rejection");
        }

        workflow.validateTransition(app.getStatus(), targetStatus);
        String fromStatus = app.getStatus();
        Instant now = Instant.now();
        app.setStatus(targetStatus);
        app.setCurrentStep(7);
        app.setVerifiedAt(now);
        app.setVerifiedBy(actor.userId());
        app.setUpdatedAt(now);
        app.setUpdatedBy(actor.userId());

        if (AdmissionWorkflowEngine.DEPT_APPROVED_LOCKED_FOR_FEE.equals(targetStatus)) {
            String enrollNo = enrollmentPrefix + "-" + Year.now().getValue() + "-"
                    + app.getId().toString().substring(0, 6).toUpperCase(Locale.ROOT);
            app.setEnrollmentNumber(enrollNo);
            app.setLockedForFeePayment(true);
            app.setRejectionReason(null);
            // Mark submitted documents as verified at Step 7
            for (AdmissionDocument d : documents.findByApplicationIdAndUniversityIdOrderByUploadedAtDesc(app.getId(), app.getUniversityId())) {
                d.setVerified(true);
                d.setVerifiedBy(actor.userId());
                d.setVerifiedAt(now);
                documents.save(d);
            }
        } else {
            app.setRejectionReason(req.comments().trim());
            app.setLockedForFeePayment(false);
        }
        applications.save(app);

        recordVerification(app, 7, actor, decision, req.comments());
        recordHistory(app, 7, 7, fromStatus, targetStatus, "DEPARTMENT_" + decision, actor, req.comments());
        recordAudit(app, actor, "DEPARTMENT_VERIFICATION_" + decision, fromStatus, targetStatus, correlationId,
                app.getEnrollmentNumber() != null ? "enrollmentNumber=" + app.getEnrollmentNumber() : req.comments());
        notificationService.emit("DEPARTMENT_VERIFICATION_" + decision, app.getUniversityId(), app.getId(),
                app.getApplicationRef(), "CONSULTANT",
                app.getEnrollmentNumber() != null
                        ? "Approved and locked for fee payment. Enrollment No: " + app.getEnrollmentNumber()
                        : "Rejected: " + req.comments(),
                correlationId);
        return getDetail(actor, app.getId());
    }

    @Transactional(readOnly = true)
    public List<ApplicationSummaryResponse> listApplications(AdmissionActor actor, String status) {
        UUID uniId = requireTenant(actor);
        String normalizedStatus = (status != null && !status.isBlank()) ? status.trim().toUpperCase(Locale.ROOT) : null;
        List<AdmissionApplication> list;
        if (actor.canViewAllInUniversity()) {
            list = normalizedStatus != null
                    ? applications.findByUniversityIdAndStatusOrderByUpdatedAtAsc(uniId, normalizedStatus)
                    : applications.findByUniversityIdOrderByCreatedAtDesc(uniId);
        } else if (actor.isConsultant()) {
            list = applications.findByUniversityIdAndConsultantIdOrderByCreatedAtDesc(uniId, actor.userId());
        } else if (actor.isTeamLeader()) {
            list = applications.findByUniversityIdAndTeamLeaderIdOrderByCreatedAtDesc(uniId, actor.userId());
        } else if (actor.isVendor()) {
            list = applications.findByUniversityIdAndVendorIdOrderByCreatedAtDesc(uniId, actor.userId());
        } else {
            throw AdmissionApiException.forbidden("Not authorised to view admission applications");
        }
        if (normalizedStatus != null && !actor.canViewAllInUniversity()) {
            list = list.stream().filter(a -> normalizedStatus.equals(a.getStatus())).toList();
        }
        return list.stream().map(this::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public ApplicationDetailResponse getDetail(AdmissionActor actor, UUID appId) {
        AdmissionApplication app = loadAndAuthorize(actor, appId);
        AdmissionApplicant applicant = applicants.findByApplicationIdAndUniversityId(app.getId(), app.getUniversityId())
                .orElse(null);
        return toDetail(app, applicant);
    }

    @Transactional(readOnly = true)
    public List<ApprovalHistoryResponse> getHistory(AdmissionActor actor, UUID appId) {
        AdmissionApplication app = loadAndAuthorize(actor, appId);
        return history.findByApplicationIdAndUniversityIdOrderByOccurredAtAsc(app.getId(), app.getUniversityId())
                .stream().map(this::toHistoryResponse).toList();
    }

    @Transactional(readOnly = true)
    public WorkflowStatusResponse getWorkflowStatus(AdmissionActor actor, UUID appId) {
        AdmissionApplication app = loadAndAuthorize(actor, appId);
        List<String> next = new ArrayList<>();
        switch (app.getStatus()) {
            case AdmissionWorkflowEngine.DRAFT, AdmissionWorkflowEngine.CORRECTION_REQUESTED -> {
                if (actor.isVendor() && actor.userId().equals(app.getVendorId())) {
                    next.add("UPDATE_DETAILS");
                    next.add("UPLOAD_DOCUMENT");
                    next.add("SUBMIT_TO_TL");
                }
            }
            case AdmissionWorkflowEngine.SUBMITTED_TO_TL -> {
                if (actor.isTeamLeader() && actor.userId().equals(app.getTeamLeaderId())) {
                    next.add("TL_REQUEST_CORRECTION");
                    next.add("TL_FORWARD_TO_CONSULTANT");
                }
            }
            case AdmissionWorkflowEngine.FORWARDED_TO_CONSULTANT -> {
                if (actor.isConsultant() && actor.userId().equals(app.getConsultantId())) {
                    next.add("UPLOAD_DOCUMENT");
                    next.add("CONSULTANT_REQUEST_CORRECTION");
                    next.add("CONSULTANT_FORWARD_TO_DEPARTMENT");
                }
            }
            case AdmissionWorkflowEngine.FORWARDED_TO_DEPARTMENT -> {
                if (actor.isDepartmentVerifier()) {
                    next.add("DEPARTMENT_APPROVE_AND_LOCK");
                    next.add("DEPARTMENT_REJECT");
                }
            }
            default -> {
                // Terminal states (Steps 8-12 are out of scope)
            }
        }
        return new WorkflowStatusResponse(
                app.getId(),
                workflowCode,
                app.getWorkflowVersion(),
                app.getCurrentStep(),
                7,
                app.getStatus(),
                workflow.isEditable(app.getStatus()),
                workflow.isTerminal(app.getStatus()),
                app.isLockedForFeePayment(),
                next
        );
    }

    @Transactional(readOnly = true)
    public List<ApplicationSummaryResponse> listPendingVerifications(AdmissionActor actor) {
        UUID uniId = requireTenant(actor);
        List<AdmissionApplication> list;
        if (actor.isDepartmentVerifier()) {
            list = applications.findByUniversityIdAndStatusOrderByUpdatedAtAsc(
                    uniId, AdmissionWorkflowEngine.FORWARDED_TO_DEPARTMENT);
        } else if (actor.isReadOnlyAdmin()) {
            list = List.of();
        } else if (actor.isConsultant()) {
            list = applications.findByUniversityIdAndConsultantIdOrderByCreatedAtDesc(uniId, actor.userId())
                    .stream()
                    .filter(a -> AdmissionWorkflowEngine.FORWARDED_TO_CONSULTANT.equals(a.getStatus()))
                    .toList();
        } else if (actor.isTeamLeader()) {
            list = applications.findByUniversityIdAndTeamLeaderIdOrderByCreatedAtDesc(uniId, actor.userId())
                    .stream()
                    .filter(a -> AdmissionWorkflowEngine.SUBMITTED_TO_TL.equals(a.getStatus()))
                    .toList();
        } else if (actor.isVendor()) {
            list = applications.findByUniversityIdAndVendorIdOrderByCreatedAtDesc(uniId, actor.userId())
                    .stream()
                    .filter(a -> AdmissionWorkflowEngine.CORRECTION_REQUESTED.equals(a.getStatus()))
                    .toList();
        } else {
            throw AdmissionApiException.forbidden("Not authorised to view pending verifications");
        }
        return list.stream().map(this::toSummary).toList();
    }

    @Transactional(readOnly = true)
    public List<AuditEventResponse> getAuditEvents(AdmissionActor actor, UUID appId) {
        AdmissionApplication app = loadAndAuthorize(actor, appId);
        return audits.findByApplicationIdAndUniversityIdOrderByOccurredAtDesc(app.getId(), app.getUniversityId())
                .stream()
                .map(ev -> new AuditEventResponse(
                        ev.getId(), ev.getApplicationId(), ev.getActorId(), ev.getActorRole(),
                        ev.getEventType(), ev.getPreviousState(), ev.getNewState(),
                        ev.getCorrelationId(), ev.getDetails(), ev.getOccurredAt()))
                .toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getDocumentDownloadReference(AdmissionActor actor, UUID appId, UUID docId) {
        AdmissionApplication app = loadAndAuthorize(actor, appId);
        AdmissionDocument doc = documents.findByIdAndApplicationIdAndUniversityId(docId, app.getId(), app.getUniversityId())
                .orElseThrow(() -> AdmissionApiException.notFound("Document not found for this application"));
        var ref = documentStorage.createDownloadReference(doc.getObjectKey(), 300);
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("documentId", doc.getId());
        out.put("fileName", doc.getFileName());
        out.put("bucket", ref.bucket());
        out.put("objectKey", ref.objectKey());
        out.put("downloadUrl", ref.url());
        out.put("expiresAt", ref.expiresAt().toString());
        return out;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listApplicationsPaged(AdmissionActor actor, String status, int page, int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), 100);
        List<ApplicationSummaryResponse> all = listApplications(actor, status);
        int from = Math.min(safePage * safeSize, all.size());
        int to = Math.min(from + safeSize, all.size());
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("content", all.subList(from, to));
        out.put("page", safePage);
        out.put("size", safeSize);
        out.put("totalElements", all.size());
        out.put("totalPages", (int) Math.ceil((double) all.size() / safeSize));
        return out;
    }

    @Transactional(readOnly = true)
    public DashboardSummaryResponse dashboardSummary(AdmissionActor actor) {
        UUID uniId = requireTenant(actor);
        return new DashboardSummaryResponse(
                applications.countByUniversityId(uniId),
                applications.countByUniversityIdAndStatus(uniId, AdmissionWorkflowEngine.DRAFT),
                applications.countByUniversityIdAndStatus(uniId, AdmissionWorkflowEngine.SUBMITTED_TO_TL),
                applications.countByUniversityIdAndStatus(uniId, AdmissionWorkflowEngine.CORRECTION_REQUESTED),
                applications.countByUniversityIdAndStatus(uniId, AdmissionWorkflowEngine.FORWARDED_TO_CONSULTANT),
                applications.countByUniversityIdAndStatus(uniId, AdmissionWorkflowEngine.FORWARDED_TO_DEPARTMENT),
                applications.countByUniversityIdAndStatus(uniId, AdmissionWorkflowEngine.DEPT_APPROVED_LOCKED_FOR_FEE),
                applications.countByUniversityIdAndStatus(uniId, AdmissionWorkflowEngine.DEPT_REJECTED)
        );
    }

    // ---- Internal helpers ----

    private UUID requireTenant(AdmissionActor actor) {
        if (actor.universityId() == null) {
            throw AdmissionApiException.badRequest("Active university context (X-Tenant-Id) is required");
        }
        return actor.universityId();
    }

    private AdmissionApplication loadAndAuthorize(AdmissionActor actor, UUID appId) {
        UUID uniId = requireTenant(actor);
        AdmissionApplication app = applications.findByIdAndUniversityId(appId, uniId)
                .orElseThrow(() -> AdmissionApiException.notFound("Admission application not found"));

        if (actor.canViewAllInUniversity()) return app;
        if (actor.isConsultant() && actor.userId().equals(app.getConsultantId())) return app;
        if (actor.isTeamLeader() && actor.userId().equals(app.getTeamLeaderId())) return app;
        if (actor.isVendor() && actor.userId().equals(app.getVendorId())) return app;

        throw AdmissionApiException.forbidden("Cross-hierarchy or cross-tenant access to this application is denied");
    }

    private void ensureVendorOrAdmin(AdmissionActor actor, AdmissionApplication app) {
        if (actor.isVendor() && actor.userId().equals(app.getVendorId())) return;
        throw AdmissionApiException.forbidden("Only the owning Vendor/Executive can modify or submit this application (Steps 1-4)");
    }

    private void checkVersion(AdmissionApplication app, long expectedVersion) {
        if (app.getVersion() != expectedVersion) {
            throw AdmissionApiException.conflict("Application has been modified concurrently. Please refresh and retry.");
        }
    }

    private void recordVerification(AdmissionApplication app, int step, AdmissionActor actor, String decision, String comments) {
        AdmissionVerification v = new AdmissionVerification();
        v.setId(UUID.randomUUID());
        v.setApplicationId(app.getId());
        v.setUniversityId(app.getUniversityId());
        v.setStepNumber(step);
        v.setVerifierRole(actor.role());
        v.setVerifierId(actor.userId());
        v.setDecision(decision);
        v.setComments(comments);
        v.setDecidedAt(Instant.now());
        verifications.save(v);
    }

    private void recordHistory(AdmissionApplication app, int fromStep, int toStep,
                               String fromStatus, String toStatus, String action,
                               AdmissionActor actor, String comments) {
        AdmissionApprovalHistory h = new AdmissionApprovalHistory();
        h.setId(UUID.randomUUID());
        h.setApplicationId(app.getId());
        h.setUniversityId(app.getUniversityId());
        h.setFromStep(fromStep);
        h.setToStep(toStep);
        h.setFromStatus(fromStatus);
        h.setToStatus(toStatus);
        h.setAction(action);
        h.setActorId(actor.userId());
        h.setActorRole(actor.role());
        h.setComments(comments);
        h.setOccurredAt(Instant.now());
        history.save(h);
    }

    private void recordAudit(AdmissionApplication app, AdmissionActor actor, String eventType,
                             String previousState, String newState, String correlationId, String details) {
        AdmissionAuditEvent ev = new AdmissionAuditEvent();
        ev.setId(UUID.randomUUID());
        ev.setApplicationId(app.getId());
        ev.setUniversityId(app.getUniversityId());
        ev.setActorId(actor.userId());
        ev.setActorRole(actor.role());
        ev.setEventType(eventType);
        ev.setPreviousState(previousState);
        ev.setNewState(newState);
        ev.setCorrelationId(correlationId);
        ev.setDetails(details);
        ev.setOccurredAt(Instant.now());
        audits.save(ev);
    }

    private String extensionOf(String fileName) {
        int idx = fileName.lastIndexOf('.');
        if (idx < 0 || idx == fileName.length() - 1) return "";
        return fileName.substring(idx + 1).trim().toLowerCase(Locale.ROOT);
    }

    private ApplicationSummaryResponse toSummary(AdmissionApplication app) {
        AdmissionApplicant a = applicants.findByApplicationIdAndUniversityId(app.getId(), app.getUniversityId()).orElse(null);
        return new ApplicationSummaryResponse(
                app.getId(), app.getUniversityId(), app.getDepartmentId(), app.getProgrammeId(), app.getAcademicSessionId(),
                app.getApplicationRef(), app.getEnrollmentNumber(),
                a != null ? a.getFullName() : "", a != null ? a.getEmail() : "",
                app.getCurrentStep(), app.getStatus(), app.getWorkflowVersion(), app.isLockedForFeePayment(),
                app.getSubmittedAt(), app.getVerifiedAt(), app.getVersion(), app.getCreatedAt(), app.getUpdatedAt()
        );
    }

    private ApplicationDetailResponse toDetail(AdmissionApplication app, AdmissionApplicant applicant) {
        List<DocumentResponse> docs = documents.findByApplicationIdAndUniversityIdOrderByUploadedAtDesc(app.getId(), app.getUniversityId())
                .stream().map(this::toDocResponse).toList();
        List<ApprovalHistoryResponse> hist = history.findByApplicationIdAndUniversityIdOrderByOccurredAtAsc(app.getId(), app.getUniversityId())
                .stream().map(this::toHistoryResponse).toList();
        ApplicantResponse ar = applicant == null ? null : new ApplicantResponse(
                applicant.getId(), applicant.getFullName(), applicant.getDateOfBirth(), applicant.getGender(),
                applicant.getEmail(), applicant.getPhone(), applicant.getAddressLine(), applicant.getCity(),
                applicant.getState(), applicant.getPostalCode(), applicant.getHighestQualification(),
                applicant.getPreviousInstitution(), applicant.getPreviousPercentage());
        return new ApplicationDetailResponse(toSummary(app), ar, docs, hist);
    }

    private DocumentResponse toDocResponse(AdmissionDocument d) {
        return new DocumentResponse(d.getId(), d.getDocumentType(), d.getFileName(), d.getContentType(),
                d.getSizeBytes(), d.getObjectKey(), d.isVerified(), d.getUploadedBy(), d.getUploadedAt());
    }

    private ApprovalHistoryResponse toHistoryResponse(AdmissionApprovalHistory h) {
        return new ApprovalHistoryResponse(h.getId(), h.getFromStep(), h.getToStep(), h.getFromStatus(),
                h.getToStatus(), h.getAction(), h.getActorId(), h.getActorRole(), h.getComments(), h.getOccurredAt());
    }
}
