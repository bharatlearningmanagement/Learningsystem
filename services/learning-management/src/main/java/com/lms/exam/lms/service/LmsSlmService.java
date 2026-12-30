package com.lms.exam.lms.service;

import com.lms.exam.lms.dto.LmsDtos.*;
import com.lms.exam.lms.entity.LmsApprovalHistory;
import com.lms.exam.lms.entity.SlmDispatch;
import com.lms.exam.lms.entity.SlmMaterial;
import com.lms.exam.lms.exception.LmsApiException;
import com.lms.exam.lms.integration.AcademicIntegrationClient;
import com.lms.exam.lms.repository.LmsApprovalHistoryRepository;
import com.lms.exam.lms.repository.SlmDispatchRepository;
import com.lms.exam.lms.repository.SlmMaterialRepository;
import com.lms.exam.lms.security.LmsActor;
import com.lms.exam.lms.storage.LmsStorageService;
import com.lms.exam.lms.workflow.LmsApprovalEngine;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@Service
public class LmsSlmService {
    private static final Set<String> VALID_FORMATS = Set.of("DIGITAL", "PRINT", "HYBRID");
    private static final Set<String> VALID_DISPATCH_MODES = Set.of("DIGITAL", "COURIER", "POST", "HANDOVER");
    private static final Set<String> VALID_DISPATCH_STATUSES = Set.of("PENDING", "DISPATCHED", "DELIVERED", "ACKNOWLEDGED", "RETURNED");

    private final SlmMaterialRepository slmRepo;
    private final SlmDispatchRepository dispatchRepo;
    private final LmsApprovalHistoryRepository historyRepo;
    private final LmsApprovalEngine approvalEngine;
    private final EnrolmentAccessGateService accessGate;
    private final AcademicIntegrationClient academicClient;
    private final LmsStorageService storage;
    private final LmsAuditAndNotificationService audit;

    public LmsSlmService(
            SlmMaterialRepository slmRepo,
            SlmDispatchRepository dispatchRepo,
            LmsApprovalHistoryRepository historyRepo,
            LmsApprovalEngine approvalEngine,
            EnrolmentAccessGateService accessGate,
            AcademicIntegrationClient academicClient,
            LmsStorageService storage,
            LmsAuditAndNotificationService audit) {
        this.slmRepo = slmRepo;
        this.dispatchRepo = dispatchRepo;
        this.historyRepo = historyRepo;
        this.approvalEngine = approvalEngine;
        this.accessGate = accessGate;
        this.academicClient = academicClient;
        this.storage = storage;
        this.audit = audit;
    }

    public List<SlmMaterial> listForStudent(LmsActor actor) {
        StudentAccessSummary access = accessGate.requireEligibleStudent(actor);
        Set<UUID> allowedSubjects = access.mappedSubjects().stream().map(SubjectSummary::subjectId).collect(java.util.stream.Collectors.toSet());
        return slmRepo.findByUniversityIdAndProgrammeStructureIdAndSemesterIdAndApprovalStatus(
                        access.universityId(), access.programmeStructureId(), access.currentSemesterId(), LmsApprovalEngine.APPROVED)
                .stream()
                .filter(s -> allowedSubjects.contains(s.getSubjectId()))
                .toList();
    }

    public Page<SlmMaterial> listForStaff(LmsActor actor, String status, Pageable pageable) {
        if (!actor.canAuthorContent() && !actor.canViewReports()) {
            throw LmsApiException.forbidden("Not authorised to view SLM catalogue");
        }
        UUID uniId = actor.requireUniversityId();
        if (status != null && !status.isBlank()) {
            return slmRepo.findByUniversityIdAndApprovalStatus(uniId, status.trim().toUpperCase(), pageable);
        }
        return slmRepo.findByUniversityId(uniId, pageable);
    }

    @Transactional
    public SlmMaterial create(LmsActor actor, CreateSlmRequest req) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Only faculty or university/department administrators can create SLM");
        }
        UUID uniId = actor.requireUniversityId();
        String code = req.slmCode().trim().toUpperCase();
        if (slmRepo.existsByUniversityIdAndSlmCode(uniId, code)) {
            throw LmsApiException.conflict("SLM code already exists in this university: " + code);
        }
        String format = req.materialFormat().trim().toUpperCase();
        if (!VALID_FORMATS.contains(format)) {
            throw LmsApiException.badRequest("Invalid materialFormat. Allowed: " + VALID_FORMATS);
        }
        academicClient.validateSubjectMapping(req.programmeStructureId(), req.semesterId(), req.subjectId(), actor.bearerToken(), uniId);

        SlmMaterial slm = new SlmMaterial();
        slm.setUniversityId(uniId);
        slm.setProgrammeStructureId(req.programmeStructureId());
        slm.setSemesterId(req.semesterId());
        slm.setSubjectId(req.subjectId());
        slm.setSlmCode(code);
        slm.setTitle(req.title().trim());
        slm.setDescription(req.description());
        slm.setMaterialFormat(format);
        slm.setEditionLabel(req.editionLabel() == null || req.editionLabel().isBlank() ? "1.0" : req.editionLabel().trim());
        slm.setApprovalStatus(LmsApprovalEngine.DRAFT);
        slm.setCreatedBy(actor.userId());
        slm.setUpdatedBy(actor.userId());
        slm.setCreatedAt(Instant.now());
        slm.setUpdatedAt(Instant.now());

        SlmMaterial saved = slmRepo.save(slm);
        audit.recordApproval(actor, uniId, "SLM", saved.getId(), null, LmsApprovalEngine.DRAFT, "CREATE", "SLM draft created");
        audit.audit(actor, uniId, "SLM_CREATED", "SLM", saved.getId(), saved.getSlmCode());
        return saved;
    }

    @Transactional
    public SlmMaterial update(LmsActor actor, UUID slmId, UpdateSlmRequest req) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Only faculty or administrators can edit SLM");
        }
        UUID uniId = actor.requireUniversityId();
        SlmMaterial slm = slmRepo.findByUniversityIdAndId(uniId, slmId)
                .orElseThrow(() -> LmsApiException.notFound("SLM not found"));
        if (!Set.of(LmsApprovalEngine.DRAFT, LmsApprovalEngine.RETURNED_FOR_CORRECTION, LmsApprovalEngine.REJECTED)
                .contains(slm.getApprovalStatus())) {
            throw LmsApiException.conflict("SLM in status " + slm.getApprovalStatus()
                    + " cannot be edited. Return it for correction first or create a new edition.");
        }
        String format = req.materialFormat().trim().toUpperCase();
        if (!VALID_FORMATS.contains(format)) {
            throw LmsApiException.badRequest("Invalid materialFormat. Allowed: " + VALID_FORMATS);
        }
        slm.setTitle(req.title().trim());
        slm.setDescription(req.description());
        slm.setMaterialFormat(format);
        slm.setEditionLabel(req.editionLabel() == null || req.editionLabel().isBlank() ? slm.getEditionLabel() : req.editionLabel().trim());
        slm.setUpdatedBy(actor.userId());
        slm.setUpdatedAt(Instant.now());
        SlmMaterial saved = slmRepo.save(slm);
        audit.audit(actor, uniId, "SLM_UPDATED", "SLM", saved.getId(), saved.getSlmCode());
        return saved;
    }

    @Transactional
    public SlmMaterial uploadFile(LmsActor actor, UUID slmId, MultipartFile file) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Not authorised to upload SLM files");
        }
        UUID uniId = actor.requireUniversityId();
        SlmMaterial slm = slmRepo.findByUniversityIdAndId(uniId, slmId)
                .orElseThrow(() -> LmsApiException.notFound("SLM not found"));
        if (LmsApprovalEngine.APPROVED.equals(slm.getApprovalStatus())) {
            throw LmsApiException.conflict("Approved SLM cannot be overwritten. Create a new edition instead.");
        }
        byte[] bytes = readBytes(file);
        String key = storage.buildTenantObjectKey(uniId, "slm", slmId, file.getOriginalFilename(), bytes.length);
        String oldKey = slm.getObjectKey();
        storage.storeBytes(key, bytes);
        try {
            slm.setObjectKey(key);
            slm.setFileName(file.getOriginalFilename());
            slm.setFileSizeBytes((long) bytes.length);
            slm.setContentType(storage.contentTypeFor(file.getOriginalFilename()));
            slm.setUpdatedBy(actor.userId());
            slm.setUpdatedAt(Instant.now());
            SlmMaterial saved = slmRepo.save(slm);
            if (oldKey != null) storage.deleteQuietly(oldKey);
            audit.audit(actor, uniId, "SLM_FILE_UPLOADED", "SLM", saved.getId(), file.getOriginalFilename());
            return saved;
        } catch (RuntimeException ex) {
            storage.deleteQuietly(key);
            throw ex;
        }
    }

    @Transactional
    public SlmMaterial submitForApproval(LmsActor actor, UUID slmId, String remarks) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Not authorised to submit SLM for approval");
        }
        UUID uniId = actor.requireUniversityId();
        SlmMaterial slm = slmRepo.findByUniversityIdAndId(uniId, slmId)
                .orElseThrow(() -> LmsApiException.notFound("SLM not found"));
        String from = slm.getApprovalStatus();
        approvalEngine.validateTransition(from, LmsApprovalEngine.SUBMITTED);
        slm.setApprovalStatus(LmsApprovalEngine.SUBMITTED);
        slm.setSubmittedBy(actor.userId());
        slm.setSubmittedAt(Instant.now());
        slm.setReviewRemarks(remarks);
        slm.setUpdatedBy(actor.userId());
        slm.setUpdatedAt(Instant.now());
        SlmMaterial saved = slmRepo.save(slm);
        audit.recordApproval(actor, uniId, "SLM", saved.getId(), from, LmsApprovalEngine.SUBMITTED, "SUBMIT", remarks);
        audit.audit(actor, uniId, "SLM_SUBMITTED", "SLM", saved.getId(), slm.getSlmCode());
        return saved;
    }

    @Transactional
    public SlmMaterial review(LmsActor actor, UUID slmId, SlmReviewRequest req) {
        if (!actor.canApproveSlm()) {
            throw LmsApiException.forbidden("Only department or university administrators can review/approve SLM");
        }
        UUID uniId = actor.requireUniversityId();
        SlmMaterial slm = slmRepo.findByUniversityIdAndId(uniId, slmId)
                .orElseThrow(() -> LmsApiException.notFound("SLM not found"));
        String target = approvalEngine.normalizeAction(req.action());
        approvalEngine.enforceSegregationOfDuties(slm.getCreatedBy(), slm.getSubmittedBy(), actor.userId(), target);
        String from = slm.getApprovalStatus();
        approvalEngine.validateTransition(from, target);

        slm.setApprovalStatus(target);
        slm.setReviewedBy(actor.userId());
        slm.setReviewRemarks(req.remarks());
        if (LmsApprovalEngine.APPROVED.equals(target)) {
            slm.setApprovedBy(actor.userId());
            slm.setApprovedAt(Instant.now());
        }
        slm.setUpdatedBy(actor.userId());
        slm.setUpdatedAt(Instant.now());
        SlmMaterial saved = slmRepo.save(slm);
        audit.recordApproval(actor, uniId, "SLM", saved.getId(), from, target, req.action().toUpperCase(), req.remarks());
        audit.audit(actor, uniId, "SLM_" + target, "SLM", saved.getId(), req.remarks());
        audit.notifyUser(uniId, slm.getCreatedBy(), "SLM_" + target,
                "SLM " + target.replace('_', ' '),
                "Self-Learning Material '" + slm.getTitle() + "' moved to " + target + ".",
                "SLM", slm.getId());
        return saved;
    }

    public List<LmsApprovalHistory> approvalHistory(LmsActor actor, UUID slmId) {
        UUID uniId = actor.requireUniversityId();
        if (!actor.canAuthorContent() && !actor.canViewReports()) {
            throw LmsApiException.forbidden("Not authorised to view SLM approval history");
        }
        return historyRepo.findByUniversityIdAndEntityTypeAndEntityIdOrderByOccurredAtAsc(uniId, "SLM", slmId);
    }

    public StoredBinary downloadFile(LmsActor actor, UUID slmId) {
        UUID uniId = actor.requireUniversityId();
        SlmMaterial slm = slmRepo.findByUniversityIdAndId(uniId, slmId)
                .orElseThrow(() -> LmsApiException.notFound("SLM not found"));
        if (actor.isStudent()) {
            StudentAccessSummary access = accessGate.requireEligibleStudent(actor);
            accessGate.requireAssignedSubject(access, slm.getSubjectId());
            if (!LmsApprovalEngine.APPROVED.equals(slm.getApprovalStatus())) {
                throw LmsApiException.forbidden("Only approved Self-Learning Material is accessible to students");
            }
        }
        if (slm.getObjectKey() == null) {
            throw LmsApiException.notFound("No digital file is attached to this SLM");
        }
        return new StoredBinary(storage.readBytes(slm.getObjectKey()), slm.getFileName(), slm.getContentType());
    }

    @Transactional
    public SlmDispatch createDispatch(LmsActor actor, CreateSlmDispatchRequest req) {
        if (!actor.canDispatchSlm()) {
            throw LmsApiException.forbidden("Only administrators can dispatch SLM");
        }
        UUID uniId = actor.requireUniversityId();
        SlmMaterial slm = slmRepo.findByUniversityIdAndId(uniId, req.slmId())
                .orElseThrow(() -> LmsApiException.notFound("SLM not found"));
        if (!LmsApprovalEngine.APPROVED.equals(slm.getApprovalStatus())) {
            throw LmsApiException.conflict("Only APPROVED Self-Learning Material may be dispatched to students");
        }
        String mode = req.dispatchMode().trim().toUpperCase();
        if (!VALID_DISPATCH_MODES.contains(mode)) {
            throw LmsApiException.badRequest("Invalid dispatchMode. Allowed: " + VALID_DISPATCH_MODES);
        }
        // Cross-verify target student enrolment against authoritative exam-management when enrolmentId is supplied
        if (req.enrolmentId() != null) {
            academicClient.verifyEnrolmentForUniversity(
                    req.enrolmentId(), req.studentId(), req.enrolmentCode(), slm.getProgrammeStructureId(),
                    actor.bearerToken(), uniId);
        }
        SlmDispatch dispatch = dispatchRepo.findByUniversityIdAndSlmIdAndStudentId(uniId, req.slmId(), req.studentId())
                .orElseGet(SlmDispatch::new);
        if (dispatch.getId() == null) {
            dispatch.setUniversityId(uniId);
            dispatch.setSlmId(req.slmId());
            dispatch.setStudentId(req.studentId());
            dispatch.setCreatedBy(actor.userId());
            dispatch.setCreatedAt(Instant.now());
        }
        dispatch.setEnrolmentCode(req.enrolmentCode().trim());
        dispatch.setDispatchMode(mode);
        dispatch.setDispatchStatus("DIGITAL".equals(mode) ? "DELIVERED" : "DISPATCHED");
        dispatch.setTrackingReference(req.trackingReference());
        dispatch.setCourierName(req.courierName());
        dispatch.setDispatchAddress(req.dispatchAddress());
        dispatch.setDispatchedAt(Instant.now());
        if ("DIGITAL".equals(mode)) {
            dispatch.setDeliveredAt(Instant.now());
        }
        dispatch.setRemarks(req.remarks());
        dispatch.setUpdatedBy(actor.userId());
        dispatch.setUpdatedAt(Instant.now());
        SlmDispatch saved = dispatchRepo.save(dispatch);
        audit.audit(actor, uniId, "SLM_DISPATCHED", "SLM_DISPATCH", saved.getId(), slm.getSlmCode() + " -> " + req.enrolmentCode());
        audit.notifyUser(uniId, req.studentId(), "SLM_DISPATCHED",
                "Study Material Ready",
                "Approved SLM '" + slm.getTitle() + "' has been made available (" + mode + ").",
                "SLM_DISPATCH", saved.getId());
        return saved;
    }

    @Transactional
    public SlmDispatch updateDispatchStatus(LmsActor actor, UUID dispatchId, UpdateDispatchStatusRequest req) {
        if (!actor.canDispatchSlm()) {
            throw LmsApiException.forbidden("Not authorised to update SLM dispatch status");
        }
        UUID uniId = actor.requireUniversityId();
        String status = req.dispatchStatus().trim().toUpperCase();
        if (!VALID_DISPATCH_STATUSES.contains(status)) {
            throw LmsApiException.badRequest("Invalid dispatchStatus. Allowed: " + VALID_DISPATCH_STATUSES);
        }
        SlmDispatch d = dispatchRepo.findByUniversityIdAndId(uniId, dispatchId)
                .orElseThrow(() -> LmsApiException.notFound("Dispatch record not found"));
        d.setDispatchStatus(status);
        if (req.trackingReference() != null) d.setTrackingReference(req.trackingReference());
        if (req.courierName() != null) d.setCourierName(req.courierName());
        if (req.remarks() != null) d.setRemarks(req.remarks());
        if ("DELIVERED".equals(status)) d.setDeliveredAt(Instant.now());
        if ("DISPATCHED".equals(status) && d.getDispatchedAt() == null) d.setDispatchedAt(Instant.now());
        d.setUpdatedBy(actor.userId());
        d.setUpdatedAt(Instant.now());
        SlmDispatch saved = dispatchRepo.save(d);
        audit.audit(actor, uniId, "SLM_DISPATCH_" + status, "SLM_DISPATCH", saved.getId(),
                saved.getEnrolmentCode() + (saved.getTrackingReference() != null ? " (" + saved.getTrackingReference() + ")" : ""));
        audit.notifyUser(uniId, saved.getStudentId(), "SLM_DISPATCH_" + status,
                "SLM Dispatch Update: " + status,
                "Your Study Material dispatch (" + saved.getEnrolmentCode() + ") is now " + status + ".",
                "SLM_DISPATCH", saved.getId());
        return saved;
    }

    @Transactional
    public SlmDispatch acknowledgeDispatch(LmsActor actor, UUID dispatchId) {
        StudentAccessSummary access = accessGate.requireEligibleStudent(actor);
        SlmDispatch d = dispatchRepo.findByUniversityIdAndId(access.universityId(), dispatchId)
                .orElseThrow(() -> LmsApiException.notFound("Dispatch record not found"));
        if (!actor.userId().equals(d.getStudentId())) {
            throw LmsApiException.forbidden("Cannot acknowledge another student's SLM dispatch");
        }
        d.setDispatchStatus("ACKNOWLEDGED");
        d.setAcknowledgedAt(Instant.now());
        d.setUpdatedBy(actor.userId());
        d.setUpdatedAt(Instant.now());
        SlmDispatch saved = dispatchRepo.save(d);
        audit.audit(actor, access.universityId(), "SLM_ACKNOWLEDGED", "SLM_DISPATCH", saved.getId(), saved.getEnrolmentCode());
        return saved;
    }

    public List<SlmDispatch> listDispatchesForStudent(LmsActor actor) {
        StudentAccessSummary access = accessGate.requireEligibleStudent(actor);
        return dispatchRepo.findByUniversityIdAndStudentId(access.universityId(), actor.userId());
    }

    public Page<SlmDispatch> listDispatchesForStaff(LmsActor actor, Pageable pageable) {
        if (!actor.canViewReports() && !actor.canDispatchSlm()) {
            throw LmsApiException.forbidden("Not authorised to view dispatch records");
        }
        return dispatchRepo.findByUniversityId(actor.requireUniversityId(), pageable);
    }

    static byte[] readBytes(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw LmsApiException.badRequest("Uploaded file must not be empty");
        }
        try {
            return file.getBytes();
        } catch (IOException ex) {
            throw LmsApiException.badRequest("Could not read uploaded file bytes");
        }
    }

    public record StoredBinary(byte[] bytes, String fileName, String contentType) {}
}
