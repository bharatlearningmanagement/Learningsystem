package com.lms.exam.lms.service;

import com.lms.exam.lms.dto.LmsDtos.*;
import com.lms.exam.lms.entity.*;
import com.lms.exam.lms.exception.LmsApiException;
import com.lms.exam.lms.integration.AcademicIntegrationClient;
import com.lms.exam.lms.repository.*;
import com.lms.exam.lms.security.LmsActor;
import com.lms.exam.lms.service.LmsSlmService.StoredBinary;
import com.lms.exam.lms.storage.LmsStorageService;
import com.lms.exam.lms.workflow.LmsApprovalEngine;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class LmsEngagementService {
    private static final Set<String> VALID_SCOPES = Set.of("UNIVERSITY", "PROGRAMME", "SUBJECT");
    private static final Set<String> VALID_PRIORITIES = Set.of("NORMAL", "IMPORTANT", "URGENT", "HIGH");
    private static final Set<String> VALID_ACTIVITY_TYPES = Set.of("READING", "CASE_STUDY", "DISCUSSION_TASK", "SELF_ASSESSMENT", "PRACTICE_EXERCISE");
    private static final Set<String> VALID_PROGRESS_TYPES = Set.of("SLM", "CONTENT", "ACTIVITY", "ASSIGNMENT");
    private static final Set<String> VALID_ASSIGNMENT_TYPES = Set.of("INTERNAL_ASSIGNMENT", "PROJECT_COMPONENT", "TERM_PAPER", "FORMATIVE_TASK");
    private static final Set<String> VALID_SUPPORT_CATEGORIES = Set.of("ACADEMIC_QUERY", "SLM_ISSUE", "CONTENT_ACCESS", "ASSIGNMENT_HELP", "TECHNICAL");
    private static final Set<String> VALID_SUPPORT_STATUSES = Set.of("OPEN", "IN_PROGRESS", "RESOLVED", "REOPENED", "CLOSED");

    private final LmsAnnouncementRepository announcementRepo;
    private final LmsActivityRepository activityRepo;
    private final LmsAssignmentRepository assignmentRepo;
    private final LmsAssignmentSubmissionRepository submissionRepo;
    private final LmsLearningProgressRepository progressRepo;
    private final LmsSupportRequestRepository supportRepo;
    private final LmsSupportResponseRepository supportRespRepo;
    private final LmsStudentAccessRepository accessRepo;
    private final SlmMaterialRepository slmRepo;
    private final SlmDispatchRepository dispatchRepo;
    private final LmsContentRepository contentRepo;
    private final LmsNotificationRepository notificationRepo;
    private final LmsAuditEventRepository auditRepo;
    private final EnrolmentAccessGateService accessGate;
    private final AcademicIntegrationClient academicClient;
    private final LmsStorageService storage;
    private final LmsAuditAndNotificationService audit;

    public LmsEngagementService(
            LmsAnnouncementRepository announcementRepo,
            LmsActivityRepository activityRepo,
            LmsAssignmentRepository assignmentRepo,
            LmsAssignmentSubmissionRepository submissionRepo,
            LmsLearningProgressRepository progressRepo,
            LmsSupportRequestRepository supportRepo,
            LmsSupportResponseRepository supportRespRepo,
            LmsStudentAccessRepository accessRepo,
            SlmMaterialRepository slmRepo,
            SlmDispatchRepository dispatchRepo,
            LmsContentRepository contentRepo,
            LmsNotificationRepository notificationRepo,
            LmsAuditEventRepository auditRepo,
            EnrolmentAccessGateService accessGate,
            AcademicIntegrationClient academicClient,
            LmsStorageService storage,
            LmsAuditAndNotificationService audit) {
        this.announcementRepo = announcementRepo;
        this.activityRepo = activityRepo;
        this.assignmentRepo = assignmentRepo;
        this.submissionRepo = submissionRepo;
        this.progressRepo = progressRepo;
        this.supportRepo = supportRepo;
        this.supportRespRepo = supportRespRepo;
        this.accessRepo = accessRepo;
        this.slmRepo = slmRepo;
        this.dispatchRepo = dispatchRepo;
        this.contentRepo = contentRepo;
        this.notificationRepo = notificationRepo;
        this.auditRepo = auditRepo;
        this.accessGate = accessGate;
        this.academicClient = academicClient;
        this.storage = storage;
        this.audit = audit;
    }

    // ==================== DASHBOARD ====================
    public DashboardResponse dashboard(LmsActor actor) {
        UUID uniId = actor.requireUniversityId();
        long unread = notificationRepo.countByUniversityIdAndRecipientUserIdAndReadFlagFalse(uniId, actor.userId());
        if (actor.isStudent()) {
            StudentAccessSummary access = accessGate.evaluateStudentAccess(actor);
            if (!access.eligible()) {
                return new DashboardResponse(actor.role(), uniId, access, 0, 0, 0, 0, 0, 0.0, 0, 0, unread);
            }
            Set<UUID> subjects = access.mappedSubjects().stream().map(SubjectSummary::subjectId).collect(Collectors.toSet());
            long slmCount = slmRepo.findByUniversityIdAndProgrammeStructureIdAndSemesterIdAndApprovalStatus(
                    uniId, access.programmeStructureId(), access.currentSemesterId(), LmsApprovalEngine.APPROVED)
                    .stream().filter(s -> subjects.contains(s.getSubjectId())).count();
            long contentCount = contentRepo.findByUniversityIdAndProgrammeStructureIdAndSemesterIdAndStatusOrderByUnitNumberAsc(
                    uniId, access.programmeStructureId(), access.currentSemesterId(), "PUBLISHED")
                    .stream().filter(c -> subjects.contains(c.getSubjectId())).count();
            long activityCount = activityRepo.findByUniversityIdAndProgrammeStructureIdAndSemesterIdAndStatus(
                    uniId, access.programmeStructureId(), access.currentSemesterId(), "PUBLISHED")
                    .stream().filter(a -> subjects.contains(a.getSubjectId())).count();
            long assignmentCount = assignmentRepo.findByUniversityIdAndProgrammeStructureIdAndSemesterIdAndStatus(
                    uniId, access.programmeStructureId(), access.currentSemesterId(), "PUBLISHED")
                    .stream().filter(a -> subjects.contains(a.getSubjectId())).count();
            long completed = progressRepo.findByUniversityIdAndStudentId(uniId, actor.userId()).size();
            long total = slmCount + contentCount + activityCount + assignmentCount;
            double pct = total == 0 ? 0.0 : Math.min(100.0, Math.round((completed * 1000.0) / total) / 10.0);
            long openTickets = supportRepo.findByUniversityIdAndStudentId(uniId, actor.userId()).stream()
                    .filter(r -> !"CLOSED".equals(r.getStatus()) && !"RESOLVED".equals(r.getStatus())).count();
            return new DashboardResponse(actor.role(), uniId, access, slmCount, contentCount, activityCount,
                    assignmentCount, completed, pct, openTickets, 0, unread);
        }

        long approvedSlm = slmRepo.countByUniversityIdAndApprovalStatus(uniId, LmsApprovalEngine.APPROVED);
        long pendingApprovals = slmRepo.countByUniversityIdAndApprovalStatus(uniId, LmsApprovalEngine.SUBMITTED)
                + slmRepo.countByUniversityIdAndApprovalStatus(uniId, LmsApprovalEngine.UNDER_REVIEW);
        long pubContent = contentRepo.countByUniversityIdAndStatus(uniId, "PUBLISHED");
        long pubActivities = activityRepo.countByUniversityIdAndStatus(uniId, "PUBLISHED");
        long pubAssignments = assignmentRepo.countByUniversityIdAndStatus(uniId, "PUBLISHED");
        long openSupport = supportRepo.countByUniversityIdAndStatus(uniId, "OPEN")
                + supportRepo.countByUniversityIdAndStatus(uniId, "IN_PROGRESS")
                + supportRepo.countByUniversityIdAndStatus(uniId, "REOPENED");
        return new DashboardResponse(actor.role(), uniId, null, approvedSlm, pubContent, pubActivities, pubAssignments,
                progressRepo.countByUniversityId(uniId), 0.0, openSupport, pendingApprovals, unread);
    }

    // ==================== ANNOUNCEMENTS ====================
    public List<LmsAnnouncement> listAnnouncementsForStudent(LmsActor actor) {
        StudentAccessSummary access = accessGate.requireEligibleStudent(actor);
        Set<UUID> subjects = access.mappedSubjects().stream().map(SubjectSummary::subjectId).collect(Collectors.toSet());
        Instant now = Instant.now();
        return announcementRepo.findByUniversityIdAndStatusOrderByPinnedDescPublishAtDesc(access.universityId(), "ACTIVE")
                .stream()
                .filter(a -> a.getExpiresAt() == null || a.getExpiresAt().isAfter(now))
                .filter(a -> switch (a.getScopeType()) {
                    case "UNIVERSITY" -> true;
                    case "PROGRAMME" -> access.programmeStructureId().equals(a.getProgrammeStructureId());
                    case "SUBJECT" -> a.getSubjectId() != null && subjects.contains(a.getSubjectId());
                    default -> false;
                })
                .toList();
    }

    public Page<LmsAnnouncement> listAnnouncementsForStaff(LmsActor actor, Pageable pageable) {
        if (!actor.canAuthorContent() && !actor.canViewReports()) {
            throw LmsApiException.forbidden("Not authorised to view announcements");
        }
        return announcementRepo.findByUniversityIdOrderByPinnedDescPublishAtDesc(actor.requireUniversityId(), pageable);
    }

    @Transactional
    public LmsAnnouncement createAnnouncement(LmsActor actor, CreateAnnouncementRequest req) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Only faculty or admins can publish announcements");
        }
        UUID uniId = actor.requireUniversityId();
        String scope = req.scopeType().trim().toUpperCase();
        if (!VALID_SCOPES.contains(scope)) {
            throw LmsApiException.badRequest("Invalid scopeType. Allowed: " + VALID_SCOPES);
        }
        if ("PROGRAMME".equals(scope) && req.programmeStructureId() == null) {
            throw LmsApiException.badRequest("programmeStructureId is required for PROGRAMME scope");
        }
        if ("SUBJECT".equals(scope) && req.subjectId() == null) {
            throw LmsApiException.badRequest("subjectId is required for SUBJECT scope");
        }
        if ("SUBJECT".equals(scope) && req.programmeStructureId() != null && req.semesterId() != null) {
            academicClient.validateSubjectMapping(req.programmeStructureId(), req.semesterId(), req.subjectId(), actor.bearerToken(), uniId);
        }
        String prio = req.priority() == null || req.priority().isBlank() ? "NORMAL" : req.priority().trim().toUpperCase();
        if (!VALID_PRIORITIES.contains(prio)) {
            prio = "NORMAL";
        }
        LmsAnnouncement a = new LmsAnnouncement();
        a.setUniversityId(uniId);
        a.setScopeType(scope);
        a.setProgrammeStructureId(req.programmeStructureId());
        a.setSemesterId(req.semesterId());
        a.setSubjectId(req.subjectId());
        a.setTitle(req.title().trim());
        a.setBody(req.body().trim());
        a.setPriority(prio);
        a.setPinned(req.pinned());
        a.setStatus("ACTIVE");
        a.setPublishAt(Instant.now());
        a.setExpiresAt(req.expiresAt());
        a.setCreatedBy(actor.userId());
        a.setUpdatedBy(actor.userId());
        a.setCreatedAt(Instant.now());
        a.setUpdatedAt(Instant.now());
        LmsAnnouncement saved = announcementRepo.save(a);
        audit.audit(actor, uniId, "ANNOUNCEMENT_CREATED", "LMS_ANNOUNCEMENT", saved.getId(), saved.getTitle());
        return saved;
    }

    @Transactional
    public LmsAnnouncement archiveAnnouncement(LmsActor actor, UUID id) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Not authorised to archive announcements");
        }
        UUID uniId = actor.requireUniversityId();
        LmsAnnouncement a = announcementRepo.findByUniversityIdAndId(uniId, id)
                .orElseThrow(() -> LmsApiException.notFound("Announcement not found"));
        a.setStatus("ARCHIVED");
        a.setUpdatedBy(actor.userId());
        a.setUpdatedAt(Instant.now());
        return announcementRepo.save(a);
    }

    // ==================== ACTIVITIES & PROGRESS ====================
    public List<LmsActivity> listActivitiesForStudent(LmsActor actor) {
        StudentAccessSummary access = accessGate.requireEligibleStudent(actor);
        Set<UUID> subjects = access.mappedSubjects().stream().map(SubjectSummary::subjectId).collect(Collectors.toSet());
        return activityRepo.findByUniversityIdAndProgrammeStructureIdAndSemesterIdAndStatus(
                        access.universityId(), access.programmeStructureId(), access.currentSemesterId(), "PUBLISHED")
                .stream().filter(a -> subjects.contains(a.getSubjectId())).toList();
    }

    public Page<LmsActivity> listActivitiesForStaff(LmsActor actor, Pageable pageable) {
        if (!actor.canAuthorContent() && !actor.canViewReports()) {
            throw LmsApiException.forbidden("Not authorised to view activities");
        }
        return activityRepo.findByUniversityId(actor.requireUniversityId(), pageable);
    }

    @Transactional
    public LmsActivity createActivity(LmsActor actor, CreateActivityRequest req) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Only faculty or admins can create learning activities");
        }
        UUID uniId = actor.requireUniversityId();
        String type = req.activityType().trim().toUpperCase();
        if (!VALID_ACTIVITY_TYPES.contains(type)) {
            throw LmsApiException.badRequest("Invalid activityType. Allowed: " + VALID_ACTIVITY_TYPES);
        }
        academicClient.validateSubjectMapping(req.programmeStructureId(), req.semesterId(), req.subjectId(), actor.bearerToken(), uniId);
        LmsActivity a = new LmsActivity();
        a.setUniversityId(uniId);
        a.setProgrammeStructureId(req.programmeStructureId());
        a.setSemesterId(req.semesterId());
        a.setSubjectId(req.subjectId());
        a.setTitle(req.title().trim());
        a.setActivityType(type);
        a.setInstructions(req.instructions().trim());
        a.setMandatory(req.mandatory());
        a.setDueAt(req.dueAt());
        a.setStatus("PUBLISHED");
        a.setCreatedBy(actor.userId());
        a.setUpdatedBy(actor.userId());
        a.setCreatedAt(Instant.now());
        a.setUpdatedAt(Instant.now());
        LmsActivity saved = activityRepo.save(a);
        audit.audit(actor, uniId, "ACTIVITY_CREATED", "LMS_ACTIVITY", saved.getId(), saved.getTitle());
        return saved;
    }

    @Transactional
    public LmsActivity updateActivity(LmsActor actor, UUID activityId, UpdateActivityRequest req) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Only faculty or admins can update learning activities");
        }
        UUID uniId = actor.requireUniversityId();
        String type = req.activityType().trim().toUpperCase();
        if (!VALID_ACTIVITY_TYPES.contains(type)) {
            throw LmsApiException.badRequest("Invalid activityType. Allowed: " + VALID_ACTIVITY_TYPES);
        }
        LmsActivity a = activityRepo.findByUniversityIdAndId(uniId, activityId)
                .orElseThrow(() -> LmsApiException.notFound("Activity not found"));
        a.setTitle(req.title().trim());
        a.setActivityType(type);
        a.setInstructions(req.instructions().trim());
        a.setMandatory(req.mandatory());
        a.setDueAt(req.dueAt());
        a.setUpdatedBy(actor.userId());
        a.setUpdatedAt(Instant.now());
        LmsActivity saved = activityRepo.save(a);
        audit.audit(actor, uniId, "ACTIVITY_UPDATED", "LMS_ACTIVITY", saved.getId(), saved.getTitle());
        return saved;
    }

    @Transactional
    public LmsActivity archiveActivity(LmsActor actor, UUID activityId) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Not authorised to archive learning activities");
        }
        UUID uniId = actor.requireUniversityId();
        LmsActivity a = activityRepo.findByUniversityIdAndId(uniId, activityId)
                .orElseThrow(() -> LmsApiException.notFound("Activity not found"));
        a.setStatus("ARCHIVED");
        a.setUpdatedBy(actor.userId());
        a.setUpdatedAt(Instant.now());
        LmsActivity saved = activityRepo.save(a);
        audit.audit(actor, uniId, "ACTIVITY_ARCHIVED", "LMS_ACTIVITY", saved.getId(), saved.getTitle());
        return saved;
    }

    @Transactional
    public LmsLearningProgress markItemComplete(LmsActor actor, CompleteItemRequest req) {
        StudentAccessSummary access = accessGate.requireEligibleStudent(actor);
        accessGate.requireAssignedSubject(access, req.subjectId());
        String type = req.itemType().trim().toUpperCase();
        if (!VALID_PROGRESS_TYPES.contains(type)) {
            throw LmsApiException.badRequest("Invalid itemType. Allowed: " + VALID_PROGRESS_TYPES);
        }
        return progressRepo.findByUniversityIdAndStudentIdAndItemTypeAndItemId(
                        access.universityId(), actor.userId(), type, req.itemId())
                .orElseGet(() -> {
                    LmsLearningProgress p = new LmsLearningProgress();
                    p.setUniversityId(access.universityId());
                    p.setStudentId(actor.userId());
                    p.setProgrammeStructureId(access.programmeStructureId());
                    p.setSemesterId(access.currentSemesterId());
                    p.setSubjectId(req.subjectId());
                    p.setItemType(type);
                    p.setItemId(req.itemId());
                    p.setReflectionNote(req.reflectionNote());
                    p.setCompletedAt(Instant.now());
                    return progressRepo.save(p);
                });
    }

    public List<LmsLearningProgress> myProgress(LmsActor actor) {
        StudentAccessSummary access = accessGate.requireEligibleStudent(actor);
        return progressRepo.findByUniversityIdAndStudentId(access.universityId(), actor.userId());
    }

    public List<SubjectProgressSummary> mySubjectProgress(LmsActor actor) {
        StudentAccessSummary access = accessGate.requireEligibleStudent(actor);
        UUID uniId = access.universityId();
        List<SubjectProgressSummary> out = new ArrayList<>();
        for (SubjectSummary sub : access.mappedSubjects()) {
            long total = slmRepo.countByUniversityIdAndProgrammeStructureIdAndSemesterIdAndSubjectIdAndApprovalStatus(
                            uniId, access.programmeStructureId(), access.currentSemesterId(), sub.subjectId(), LmsApprovalEngine.APPROVED)
                    + contentRepo.countByUniversityIdAndProgrammeStructureIdAndSemesterIdAndSubjectIdAndStatus(
                            uniId, access.programmeStructureId(), access.currentSemesterId(), sub.subjectId(), "PUBLISHED")
                    + activityRepo.countByUniversityIdAndProgrammeStructureIdAndSemesterIdAndSubjectIdAndStatus(
                            uniId, access.programmeStructureId(), access.currentSemesterId(), sub.subjectId(), "PUBLISHED")
                    + assignmentRepo.countByUniversityIdAndProgrammeStructureIdAndSemesterIdAndSubjectIdAndStatus(
                            uniId, access.programmeStructureId(), access.currentSemesterId(), sub.subjectId(), "PUBLISHED");
            long completed = progressRepo.countByUniversityIdAndStudentIdAndSubjectId(uniId, actor.userId(), sub.subjectId());
            double pct = total == 0 ? 0.0 : Math.min(100.0, Math.round((completed * 1000.0) / total) / 10.0);
            out.add(new SubjectProgressSummary(sub.subjectId(), total, completed, pct));
        }
        return out;
    }

    // ==================== ASSIGNMENTS & INTERNAL COMPONENTS ====================
    public List<LmsAssignment> listAssignmentsForStudent(LmsActor actor) {
        StudentAccessSummary access = accessGate.requireEligibleStudent(actor);
        Set<UUID> subjects = access.mappedSubjects().stream().map(SubjectSummary::subjectId).collect(Collectors.toSet());
        return assignmentRepo.findByUniversityIdAndProgrammeStructureIdAndSemesterIdAndStatus(
                        access.universityId(), access.programmeStructureId(), access.currentSemesterId(), "PUBLISHED")
                .stream().filter(a -> subjects.contains(a.getSubjectId())).toList();
    }

    public Page<LmsAssignment> listAssignmentsForStaff(LmsActor actor, Pageable pageable) {
        if (!actor.canAuthorContent() && !actor.canReviewSubmissions() && !actor.canViewReports()) {
            throw LmsApiException.forbidden("Not authorised to view assignments");
        }
        return assignmentRepo.findByUniversityId(actor.requireUniversityId(), pageable);
    }

    @Transactional
    public LmsAssignment createAssignment(LmsActor actor, CreateAssignmentRequest req) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Only faculty or admins can create assignments");
        }
        UUID uniId = actor.requireUniversityId();
        String type = req.assignmentType() == null || req.assignmentType().isBlank()
                ? "INTERNAL_ASSIGNMENT" : req.assignmentType().trim().toUpperCase();
        if (!VALID_ASSIGNMENT_TYPES.contains(type)) {
            throw LmsApiException.badRequest("Invalid assignmentType. Allowed: " + VALID_ASSIGNMENT_TYPES);
        }
        academicClient.validateSubjectMapping(req.programmeStructureId(), req.semesterId(), req.subjectId(), actor.bearerToken(), uniId);
        LmsAssignment a = new LmsAssignment();
        a.setUniversityId(uniId);
        a.setProgrammeStructureId(req.programmeStructureId());
        a.setSemesterId(req.semesterId());
        a.setSubjectId(req.subjectId());
        a.setTitle(req.title().trim());
        a.setInstructions(req.instructions().trim());
        a.setAssignmentType(type);
        a.setMaxMarks(req.maxMarks());
        a.setWeightagePct(req.weightagePct() == null ? java.math.BigDecimal.ZERO : req.weightagePct());
        a.setDueAt(req.dueAt());
        a.setAllowLateSubmission(req.allowLateSubmission());
        a.setAllowResubmission(req.allowResubmission());
        a.setMaxAttempts(req.maxAttempts());
        a.setStatus("DRAFT");
        a.setCreatedBy(actor.userId());
        a.setUpdatedBy(actor.userId());
        a.setCreatedAt(Instant.now());
        a.setUpdatedAt(Instant.now());
        LmsAssignment saved = assignmentRepo.save(a);
        audit.audit(actor, uniId, "ASSIGNMENT_CREATED", "LMS_ASSIGNMENT", saved.getId(), saved.getTitle());
        return saved;
    }

    @Transactional
    public LmsAssignment updateAssignment(LmsActor actor, UUID assignmentId, UpdateAssignmentRequest req) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Only faculty or admins can update assignments");
        }
        UUID uniId = actor.requireUniversityId();
        LmsAssignment a = assignmentRepo.findByUniversityIdAndId(uniId, assignmentId)
                .orElseThrow(() -> LmsApiException.notFound("Assignment not found"));
        String type = req.assignmentType() == null || req.assignmentType().isBlank()
                ? a.getAssignmentType() : req.assignmentType().trim().toUpperCase();
        if (!VALID_ASSIGNMENT_TYPES.contains(type)) {
            throw LmsApiException.badRequest("Invalid assignmentType. Allowed: " + VALID_ASSIGNMENT_TYPES);
        }
        a.setTitle(req.title().trim());
        a.setInstructions(req.instructions().trim());
        a.setAssignmentType(type);
        a.setMaxMarks(req.maxMarks());
        a.setWeightagePct(req.weightagePct() == null ? java.math.BigDecimal.ZERO : req.weightagePct());
        a.setDueAt(req.dueAt());
        a.setAllowLateSubmission(req.allowLateSubmission());
        a.setAllowResubmission(req.allowResubmission());
        a.setMaxAttempts(req.maxAttempts());
        a.setUpdatedBy(actor.userId());
        a.setUpdatedAt(Instant.now());
        LmsAssignment saved = assignmentRepo.save(a);
        audit.audit(actor, uniId, "ASSIGNMENT_UPDATED", "LMS_ASSIGNMENT", saved.getId(), saved.getTitle());
        return saved;
    }

    @Transactional
    public LmsAssignment closeAssignment(LmsActor actor, UUID assignmentId) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Not authorised to close assignments");
        }
        UUID uniId = actor.requireUniversityId();
        LmsAssignment a = assignmentRepo.findByUniversityIdAndId(uniId, assignmentId)
                .orElseThrow(() -> LmsApiException.notFound("Assignment not found"));
        a.setStatus("CLOSED");
        a.setUpdatedBy(actor.userId());
        a.setUpdatedAt(Instant.now());
        LmsAssignment saved = assignmentRepo.save(a);
        audit.audit(actor, uniId, "ASSIGNMENT_CLOSED", "LMS_ASSIGNMENT", saved.getId(), saved.getTitle());
        return saved;
    }

    @Transactional
    public LmsAssignment uploadAssignmentAttachment(LmsActor actor, UUID assignmentId, MultipartFile file) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Not authorised to upload assignment attachments");
        }
        UUID uniId = actor.requireUniversityId();
        LmsAssignment a = assignmentRepo.findByUniversityIdAndId(uniId, assignmentId)
                .orElseThrow(() -> LmsApiException.notFound("Assignment not found"));
        byte[] bytes = LmsSlmService.readBytes(file);
        String key = storage.buildTenantObjectKey(uniId, "assignments", assignmentId, file.getOriginalFilename(), bytes.length);
        String oldKey = a.getAttachmentObjectKey();
        storage.storeBytes(key, bytes);
        try {
            a.setAttachmentObjectKey(key);
            a.setAttachmentFileName(file.getOriginalFilename());
            a.setUpdatedBy(actor.userId());
            a.setUpdatedAt(Instant.now());
            LmsAssignment saved = assignmentRepo.save(a);
            if (oldKey != null) storage.deleteQuietly(oldKey);
            audit.audit(actor, uniId, "ASSIGNMENT_FILE_UPLOADED", "LMS_ASSIGNMENT", saved.getId(), file.getOriginalFilename());
            return saved;
        } catch (RuntimeException ex) {
            storage.deleteQuietly(key);
            throw ex;
        }
    }

    public StoredBinary downloadAssignmentAttachment(LmsActor actor, UUID assignmentId) {
        UUID uniId = actor.requireUniversityId();
        LmsAssignment a = assignmentRepo.findByUniversityIdAndId(uniId, assignmentId)
                .orElseThrow(() -> LmsApiException.notFound("Assignment not found"));
        if (actor.isStudent()) {
            StudentAccessSummary access = accessGate.requireEligibleStudent(actor);
            accessGate.requireAssignedSubject(access, a.getSubjectId());
            if (!"PUBLISHED".equals(a.getStatus()) && !"CLOSED".equals(a.getStatus())) {
                throw LmsApiException.forbidden("Assignment attachment is not available");
            }
        }
        if (a.getAttachmentObjectKey() == null) {
            throw LmsApiException.notFound("No attachment exists on this assignment");
        }
        return new StoredBinary(
                storage.readBytes(a.getAttachmentObjectKey()),
                a.getAttachmentFileName(),
                storage.contentTypeFor(a.getAttachmentFileName()));
    }

    @Transactional
    public LmsAssignment publishAssignment(LmsActor actor, UUID assignmentId) {
        if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Not authorised to publish assignments");
        }
        UUID uniId = actor.requireUniversityId();
        LmsAssignment a = assignmentRepo.findByUniversityIdAndId(uniId, assignmentId)
                .orElseThrow(() -> LmsApiException.notFound("Assignment not found"));
        a.setStatus("PUBLISHED");
        a.setPublishedAt(Instant.now());
        a.setPublishedBy(actor.userId());
        a.setUpdatedBy(actor.userId());
        a.setUpdatedAt(Instant.now());
        LmsAssignment saved = assignmentRepo.save(a);
        audit.audit(actor, uniId, "ASSIGNMENT_PUBLISHED", "LMS_ASSIGNMENT", saved.getId(), saved.getTitle());
        return saved;
    }

    @Transactional
    public LmsAssignmentSubmission submitAssignment(LmsActor actor, UUID assignmentId, String submissionText, MultipartFile file) {
        StudentAccessSummary access = accessGate.requireEligibleStudent(actor);
        UUID uniId = access.universityId();
        LmsAssignment a = assignmentRepo.findByUniversityIdAndId(uniId, assignmentId)
                .orElseThrow(() -> LmsApiException.notFound("Assignment not found"));
        if (!"PUBLISHED".equals(a.getStatus())) {
            throw LmsApiException.conflict("This assignment is not open for submission");
        }
        accessGate.requireAssignedSubject(access, a.getSubjectId());

        boolean late = a.getDueAt() != null && Instant.now().isAfter(a.getDueAt());
        if (late && !a.isAllowLateSubmission()) {
            throw LmsApiException.conflict("Assignment deadline has passed and late submission is not allowed");
        }
        if ((submissionText == null || submissionText.isBlank()) && (file == null || file.isEmpty())) {
            throw LmsApiException.badRequest("Provide either submission text or an attachment file");
        }

        List<LmsAssignmentSubmission> existing = submissionRepo
                .findByUniversityIdAndAssignmentIdAndStudentIdOrderByAttemptNumberDesc(uniId, assignmentId, actor.userId());
        int nextAttempt = 1;
        if (!existing.isEmpty()) {
            if (!a.isAllowResubmission()) {
                throw LmsApiException.conflict("Resubmission is not permitted for this assignment");
            }
            nextAttempt = existing.get(0).getAttemptNumber() + 1;
            if (nextAttempt > a.getMaxAttempts()) {
                throw LmsApiException.conflict("Maximum submission attempts (" + a.getMaxAttempts() + ") reached");
            }
        }

        String objectKey = null;
        String fileName = null;
        Long fileSize = null;
        String contentType = null;
        if (file != null && !file.isEmpty()) {
            byte[] bytes = LmsSlmService.readBytes(file);
            objectKey = storage.buildTenantObjectKey(uniId, "submissions", assignmentId, file.getOriginalFilename(), bytes.length);
            storage.storeBytes(objectKey, bytes);
            fileName = file.getOriginalFilename();
            fileSize = (long) bytes.length;
            contentType = storage.contentTypeFor(fileName);
        }

        try {
            LmsAssignmentSubmission sub = new LmsAssignmentSubmission();
            sub.setUniversityId(uniId);
            sub.setAssignmentId(assignmentId);
            sub.setStudentId(actor.userId());
            sub.setEnrolmentCode(access.enrolmentCode());
            sub.setAttemptNumber(nextAttempt);
            sub.setSubmissionText(submissionText);
            sub.setObjectKey(objectKey);
            sub.setFileName(fileName);
            sub.setFileSizeBytes(fileSize);
            sub.setContentType(contentType);
            sub.setLateSubmission(late);
            sub.setStatus("SUBMITTED");
            sub.setSubmittedAt(Instant.now());
            sub.setUpdatedAt(Instant.now());
            LmsAssignmentSubmission saved = submissionRepo.save(sub);

            // Record progress directly using already-verified enrolment context (avoids redundant HTTP call)
            progressRepo.findByUniversityIdAndStudentIdAndItemTypeAndItemId(uniId, actor.userId(), "ASSIGNMENT", a.getId())
                    .orElseGet(() -> {
                        LmsLearningProgress p = new LmsLearningProgress();
                        p.setUniversityId(uniId);
                        p.setStudentId(actor.userId());
                        p.setProgrammeStructureId(a.getProgrammeStructureId());
                        p.setSemesterId(a.getSemesterId());
                        p.setSubjectId(a.getSubjectId());
                        p.setItemType("ASSIGNMENT");
                        p.setItemId(a.getId());
                        p.setReflectionNote("Submitted attempt " + saved.getAttemptNumber());
                        p.setCompletedAt(Instant.now());
                        return progressRepo.save(p);
                    });
            audit.audit(actor, uniId, "ASSIGNMENT_SUBMITTED", "LMS_SUBMISSION", saved.getId(), "Attempt " + nextAttempt);
            return saved;
        } catch (RuntimeException ex) {
            if (objectKey != null) storage.deleteQuietly(objectKey);
            throw ex;
        }
    }

    public List<LmsAssignmentSubmission> mySubmissions(LmsActor actor) {
        StudentAccessSummary access = accessGate.requireEligibleStudent(actor);
        return submissionRepo.findByUniversityIdAndStudentId(access.universityId(), actor.userId());
    }

    public Page<LmsAssignmentSubmission> listSubmissionsForStaff(LmsActor actor, UUID assignmentId, Pageable pageable) {
        if (!actor.canReviewSubmissions()) {
            throw LmsApiException.forbidden("Not authorised to review assignment submissions");
        }
        return submissionRepo.findByUniversityIdAndAssignmentIdOrderBySubmittedAtDesc(actor.requireUniversityId(), assignmentId, pageable);
    }

    @Transactional
    public LmsAssignmentSubmission reviewSubmission(LmsActor actor, UUID submissionId, ReviewSubmissionRequest req) {
        if (!actor.canReviewSubmissions()) {
            throw LmsApiException.forbidden("Not authorised to review or grade assignment submissions");
        }
        UUID uniId = actor.requireUniversityId();
        LmsAssignmentSubmission sub = submissionRepo.findByUniversityIdAndId(uniId, submissionId)
                .orElseThrow(() -> LmsApiException.notFound("Submission not found"));
        LmsAssignment assignment = assignmentRepo.findByUniversityIdAndId(uniId, sub.getAssignmentId())
                .orElseThrow(() -> LmsApiException.notFound("Assignment not found"));
        String status = req.status().trim().toUpperCase();
        if (!Set.of("UNDER_REVIEW", "GRADED", "RETURNED_FOR_RESUBMIT").contains(status)) {
            throw LmsApiException.badRequest("Invalid review status. Allowed: UNDER_REVIEW, GRADED, RETURNED_FOR_RESUBMIT");
        }
        if ("GRADED".equals(status)) {
            if (req.internalScore() == null) {
                throw LmsApiException.badRequest("internalScore is required when status is GRADED");
            }
            if (req.internalScore().compareTo(assignment.getMaxMarks()) > 0) {
                throw LmsApiException.badRequest("Internal score cannot exceed maxMarks (" + assignment.getMaxMarks() + ")");
            }
            sub.setInternalScore(req.internalScore());
            sub.setGradedBy(actor.userId());
            sub.setGradedAt(Instant.now());
        }
        sub.setStatus(status);
        sub.setFeedback(req.feedback());
        sub.setUpdatedAt(Instant.now());
        LmsAssignmentSubmission saved = submissionRepo.save(sub);
        audit.audit(actor, uniId, "SUBMISSION_" + status, "LMS_SUBMISSION", saved.getId(), "Score: " + saved.getInternalScore());
        audit.notifyUser(uniId, saved.getStudentId(), "ASSIGNMENT_" + status,
                "Assignment " + status.replace('_', ' '),
                "Your submission for '" + assignment.getTitle() + "' is now " + status + ".",
                "LMS_SUBMISSION", saved.getId());
        return saved;
    }

    public StoredBinary downloadSubmissionFile(LmsActor actor, UUID submissionId) {
        UUID uniId = actor.requireUniversityId();
        LmsAssignmentSubmission sub = submissionRepo.findByUniversityIdAndId(uniId, submissionId)
                .orElseThrow(() -> LmsApiException.notFound("Submission not found"));
        if (actor.isStudent() && !actor.userId().equals(sub.getStudentId())) {
            throw LmsApiException.forbidden("Cannot access another student's assignment submission");
        }
        if (!actor.isStudent() && !actor.canReviewSubmissions()) {
            throw LmsApiException.forbidden("Not authorised to download submissions");
        }
        if (sub.getObjectKey() == null) {
            throw LmsApiException.notFound("No attachment exists on this submission");
        }
        return new StoredBinary(storage.readBytes(sub.getObjectKey()), sub.getFileName(), sub.getContentType());
    }

    // ==================== ACADEMIC SUPPORT ====================
    public Page<LmsSupportRequest> listSupportRequests(LmsActor actor, String status, Pageable pageable) {
        UUID uniId = actor.requireUniversityId();
        if (actor.isStudent()) {
            accessGate.requireEligibleStudent(actor);
            return supportRepo.findByUniversityIdAndStudentIdOrderByCreatedAtDesc(uniId, actor.userId(), pageable);
        }
        if (!actor.canAuthorContent() && !actor.canViewReports()) {
            throw LmsApiException.forbidden("Not authorised to view academic support requests");
        }
        if (status != null && !status.isBlank()) {
            return supportRepo.findByUniversityIdAndStatusOrderByCreatedAtDesc(uniId, status.trim().toUpperCase(), pageable);
        }
        return supportRepo.findByUniversityIdOrderByCreatedAtDesc(uniId, pageable);
    }

    @Transactional
    public LmsSupportRequest createSupportRequest(LmsActor actor, CreateSupportRequest req) {
        StudentAccessSummary access = accessGate.requireEligibleStudent(actor);
        String cat = req.category().trim().toUpperCase();
        if (!VALID_SUPPORT_CATEGORIES.contains(cat)) {
            throw LmsApiException.badRequest("Invalid category. Allowed: " + VALID_SUPPORT_CATEGORIES);
        }
        if (req.subjectId() != null) {
            accessGate.requireAssignedSubject(access, req.subjectId());
        }
        String prio = req.priority() == null || req.priority().isBlank() ? "NORMAL" : req.priority().trim().toUpperCase();
        if (!VALID_PRIORITIES.contains(prio)) prio = "NORMAL";
        LmsSupportRequest r = new LmsSupportRequest();
        r.setUniversityId(access.universityId());
        r.setStudentId(actor.userId());
        r.setEnrolmentCode(access.enrolmentCode());
        r.setProgrammeStructureId(access.programmeStructureId());
        r.setSemesterId(access.currentSemesterId());
        r.setSubjectId(req.subjectId());
        r.setCategory(cat);
        r.setSubjectLine(req.subjectLine().trim());
        r.setDescription(req.description().trim());
        r.setPriority(prio);
        r.setStatus("OPEN");
        r.setCreatedAt(Instant.now());
        r.setUpdatedAt(Instant.now());
        LmsSupportRequest saved = supportRepo.save(r);
        audit.audit(actor, access.universityId(), "SUPPORT_CREATED", "LMS_SUPPORT", saved.getId(), saved.getSubjectLine());
        return saved;
    }

    public List<LmsSupportResponse> listSupportResponses(LmsActor actor, UUID requestId) {
        UUID uniId = actor.requireUniversityId();
        LmsSupportRequest req = supportRepo.findByUniversityIdAndId(uniId, requestId)
                .orElseThrow(() -> LmsApiException.notFound("Support request not found"));
        if (actor.isStudent() && !actor.userId().equals(req.getStudentId())) {
            throw LmsApiException.forbidden("Cannot access another student's support request");
        }
        return supportRespRepo.findByUniversityIdAndRequestIdOrderByCreatedAtAsc(uniId, requestId);
    }

    @Transactional
    public LmsSupportResponse addSupportResponse(LmsActor actor, UUID requestId, SupportResponseRequest body) {
        UUID uniId = actor.requireUniversityId();
        LmsSupportRequest req = supportRepo.findByUniversityIdAndId(uniId, requestId)
                .orElseThrow(() -> LmsApiException.notFound("Support request not found"));
        if (actor.isStudent()) {
            if (!actor.userId().equals(req.getStudentId())) {
                throw LmsApiException.forbidden("Cannot reply to another student's support request");
            }
        } else if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Not authorised to respond to support requests");
        }
        LmsSupportResponse resp = new LmsSupportResponse();
        resp.setUniversityId(uniId);
        resp.setRequestId(requestId);
        resp.setAuthorId(actor.userId());
        resp.setAuthorRole(actor.role());
        resp.setMessage(body.message().trim());
        resp.setCreatedAt(Instant.now());
        LmsSupportResponse saved = supportRespRepo.save(resp);
        if (!actor.isStudent() && "OPEN".equals(req.getStatus())) {
            req.setStatus("IN_PROGRESS");
            req.setAssignedTo(actor.userId());
            req.setUpdatedAt(Instant.now());
            supportRepo.save(req);
            audit.notifyUser(uniId, req.getStudentId(), "SUPPORT_REPLIED",
                    "Academic Support Reply", "A faculty member responded to: " + req.getSubjectLine(),
                    "LMS_SUPPORT", req.getId());
        }
        return saved;
    }

    @Transactional
    public LmsSupportRequest updateSupportStatus(LmsActor actor, UUID requestId, UpdateSupportStatusRequest req) {
        UUID uniId = actor.requireUniversityId();
        LmsSupportRequest r = supportRepo.findByUniversityIdAndId(uniId, requestId)
                .orElseThrow(() -> LmsApiException.notFound("Support request not found"));
        String status = req.status().trim().toUpperCase();
        if (!VALID_SUPPORT_STATUSES.contains(status)) {
            throw LmsApiException.badRequest("Invalid support status. Allowed: " + VALID_SUPPORT_STATUSES);
        }
        if (actor.isStudent()) {
            if (!actor.userId().equals(r.getStudentId())) {
                throw LmsApiException.forbidden("Cannot modify another student's support request");
            }
            if (!"REOPENED".equals(status) && !"CLOSED".equals(status)) {
                throw LmsApiException.forbidden("Students may only REOPEN or CLOSE their own support requests");
            }
        } else if (!actor.canAuthorContent()) {
            throw LmsApiException.forbidden("Not authorised to update support status");
        }
        r.setStatus(status);
        if (req.resolutionSummary() != null) r.setResolutionSummary(req.resolutionSummary());
        if (req.assignedTo() != null) r.setAssignedTo(req.assignedTo());
        if ("RESOLVED".equals(status)) r.setResolvedAt(Instant.now());
        r.setUpdatedAt(Instant.now());
        return supportRepo.save(r);
    }

    // ==================== NOTIFICATIONS ====================
    public Page<LmsNotification> myNotifications(LmsActor actor, Pageable pageable) {
        return notificationRepo.findByUniversityIdAndRecipientUserIdOrderByCreatedAtDesc(
                actor.requireUniversityId(), actor.userId(), pageable);
    }

    @Transactional
    public LmsNotification markNotificationRead(LmsActor actor, UUID notificationId) {
        LmsNotification n = notificationRepo.findByUniversityIdAndRecipientUserIdAndId(
                        actor.requireUniversityId(), actor.userId(), notificationId)
                .orElseThrow(() -> LmsApiException.notFound("Notification not found"));
        n.setReadFlag(true);
        return notificationRepo.save(n);
    }

    @Transactional
    public int markAllNotificationsRead(LmsActor actor) {
        List<LmsNotification> unread = notificationRepo.findByUniversityIdAndRecipientUserIdAndReadFlagFalse(
                actor.requireUniversityId(), actor.userId());
        for (LmsNotification n : unread) {
            n.setReadFlag(true);
        }
        notificationRepo.saveAll(unread);
        return unread.size();
    }

    public Page<LmsAuditEvent> listAuditEvents(LmsActor actor, Pageable pageable) {
        if (!actor.canViewReports()) {
            throw LmsApiException.forbidden("Not authorised to view LMS audit trail");
        }
        return auditRepo.findByUniversityIdOrderByOccurredAtDesc(actor.requireUniversityId(), pageable);
    }

    // ==================== REPORTS & INTERNAL COMPONENT EVIDENCE (DOC 2 SEC D) ====================
    public LmsReportSummary reportSummary(LmsActor actor) {
        if (!actor.canViewReports()) {
            throw LmsApiException.forbidden("Not authorised to view LMS reports");
        }
        UUID uniId = actor.requireUniversityId();
        return new LmsReportSummary(
                uniId,
                accessRepo.countByUniversityIdAndAccessStatus(uniId, "ACTIVE"),
                accessRepo.countByUniversityIdAndAccessStatus(uniId, "HOLD")
                        + accessRepo.countByUniversityIdAndAccessStatus(uniId, "SUSPENDED"),
                slmRepo.countByUniversityIdAndApprovalStatus(uniId, LmsApprovalEngine.APPROVED),
                slmRepo.countByUniversityIdAndApprovalStatus(uniId, LmsApprovalEngine.SUBMITTED)
                        + slmRepo.countByUniversityIdAndApprovalStatus(uniId, LmsApprovalEngine.UNDER_REVIEW),
                dispatchRepo.countByUniversityIdAndDispatchStatus(uniId, "DISPATCHED")
                        + dispatchRepo.countByUniversityIdAndDispatchStatus(uniId, "DELIVERED"),
                dispatchRepo.countByUniversityIdAndDispatchStatus(uniId, "ACKNOWLEDGED"),
                contentRepo.countByUniversityIdAndStatus(uniId, "PUBLISHED"),
                assignmentRepo.countByUniversityIdAndStatus(uniId, "PUBLISHED"),
                submissionRepo.countByUniversityIdAndStatus(uniId, "GRADED"),
                submissionRepo.countByUniversityIdAndStatus(uniId, "SUBMITTED")
                        + submissionRepo.countByUniversityIdAndStatus(uniId, "UNDER_REVIEW"),
                supportRepo.countByUniversityIdAndStatus(uniId, "OPEN")
                        + supportRepo.countByUniversityIdAndStatus(uniId, "IN_PROGRESS")
                        + supportRepo.countByUniversityIdAndStatus(uniId, "REOPENED"),
                supportRepo.countByUniversityIdAndStatus(uniId, "RESOLVED")
                        + supportRepo.countByUniversityIdAndStatus(uniId, "CLOSED"),
                progressRepo.countByUniversityId(uniId)
        );
    }

    public List<InternalComponentEvidence> internalComponentEvidence(LmsActor actor, UUID subjectId, UUID semesterId) {
        if (!actor.canViewReports()) {
            throw LmsApiException.forbidden("Not authorised to export internal component evidence");
        }
        UUID uniId = actor.requireUniversityId();
        Map<UUID, LmsAssignment> assignments = assignmentRepo.findByUniversityId(uniId, Pageable.unpaged())
                .stream().collect(Collectors.toMap(LmsAssignment::getId, a -> a));
        return submissionRepo.findByUniversityIdAndStatus(uniId, "GRADED").stream()
                .map(sub -> {
                    LmsAssignment a = assignments.get(sub.getAssignmentId());
                    if (a == null) return null;
                    if (subjectId != null && !subjectId.equals(a.getSubjectId())) return null;
                    if (semesterId != null && !semesterId.equals(a.getSemesterId())) return null;
                    return new InternalComponentEvidence(
                            sub.getId(), uniId, a.getId(), a.getTitle(), a.getAssignmentType(),
                            sub.getStudentId(), sub.getEnrolmentCode(),
                            a.getProgrammeStructureId(), a.getSemesterId(), a.getSubjectId(),
                            sub.getInternalScore(), a.getMaxMarks(), a.getWeightagePct(),
                            sub.getGradedAt(), sub.getGradedBy());
                })
                .filter(Objects::nonNull)
                .toList();
    }
}
