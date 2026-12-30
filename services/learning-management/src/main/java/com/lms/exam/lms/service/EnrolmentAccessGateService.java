package com.lms.exam.lms.service;

import com.lms.exam.lms.dto.LmsDtos.AccessActivationRequest;
import com.lms.exam.lms.dto.LmsDtos.AccessStatusRequest;
import com.lms.exam.lms.dto.LmsDtos.StudentAccessSummary;
import com.lms.exam.lms.dto.LmsDtos.SubjectSummary;
import com.lms.exam.lms.entity.LmsStudentAccess;
import com.lms.exam.lms.exception.LmsApiException;
import com.lms.exam.lms.integration.AcademicIntegrationClient;
import com.lms.exam.lms.integration.AcademicIntegrationClient.MappedSubject;
import com.lms.exam.lms.integration.AcademicIntegrationClient.StudentEnrolmentSnapshot;
import com.lms.exam.lms.repository.LmsStudentAccessRepository;
import com.lms.exam.lms.security.LmsActor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * Primary LMS Access Gate enforcing student academic enrolment verification.
 * Admission completion alone never unlocks unrestricted LMS access.
 */
@Service
public class EnrolmentAccessGateService {
    private static final Set<String> VALID_ACCESS_STATUSES = Set.of("ACTIVE", "HOLD", "SUSPENDED", "EXPIRED", "COMPLETED");

    private final AcademicIntegrationClient academicClient;
    private final LmsStudentAccessRepository accessRepo;
    private final LmsAuditAndNotificationService audit;

    public EnrolmentAccessGateService(
            AcademicIntegrationClient academicClient,
            LmsStudentAccessRepository accessRepo,
            LmsAuditAndNotificationService audit) {
        this.academicClient = academicClient;
        this.accessRepo = accessRepo;
        this.audit = audit;
    }

    public StudentAccessSummary evaluateStudentAccess(LmsActor actor) {
        UUID uniId = actor.requireUniversityId();
        List<StudentEnrolmentSnapshot> enrolments = academicClient.fetchMyEnrolments(actor.bearerToken(), uniId);
        List<StudentEnrolmentSnapshot> uniEnrolments = enrolments.stream()
                .filter(e -> e.universityId() == null || uniId.equals(e.universityId()))
                .toList();

        if (uniEnrolments.isEmpty()) {
            return new StudentAccessSummary(
                    false,
                    "No academic enrolment found for your account in the selected university.",
                    uniId, actor.userId(), null, null, "MISSING", "PENDING", null,
                    null, null, null, null, List.of());
        }

        StudentEnrolmentSnapshot active = uniEnrolments.stream()
                .filter(StudentEnrolmentSnapshot::isActive)
                .findFirst()
                .orElse(uniEnrolments.get(0));

        if (!active.isActive()) {
            return new StudentAccessSummary(
                    false,
                    "Your academic enrolment status is " + active.enrolmentStatus() + ". Active enrolment is required for LMS access.",
                    uniId, actor.userId(), active.id(), active.enrolmentCode(), active.enrolmentStatus(),
                    "HOLD", "Enrolment is not active", active.programmeName(), active.programmeStructureId(),
                    active.currentSemesterId(), active.currentSemesterName(), List.of());
        }

        LmsStudentAccess override = accessRepo
                .findByUniversityIdAndStudentIdAndEnrolmentId(uniId, actor.userId(), active.id())
                .orElse(null);

        if (override != null && !"ACTIVE".equalsIgnoreCase(override.getAccessStatus())) {
            return new StudentAccessSummary(
                    false,
                    "LMS access is currently " + override.getAccessStatus()
                            + (override.getHoldReason() == null ? "" : ": " + override.getHoldReason()),
                    uniId, actor.userId(), active.id(), active.enrolmentCode(), active.enrolmentStatus(),
                    override.getAccessStatus(), override.getHoldReason(), active.programmeName(),
                    active.programmeStructureId(), active.currentSemesterId(), active.currentSemesterName(), List.of());
        }

        List<MappedSubject> subjects = academicClient.fetchMappedSubjects(
                active.programmeStructureId(), active.currentSemesterId(), actor.bearerToken(), uniId);
        List<SubjectSummary> subjectSummaries = subjects.stream()
                .map(s -> new SubjectSummary(s.subjectId(), s.subjectCode(), s.subjectName(),
                        s.subjectType(), s.credits(), s.isMandatory()))
                .toList();

        return new StudentAccessSummary(
                true,
                "Authorised via active academic enrolment " + active.enrolmentCode(),
                uniId, actor.userId(), active.id(), active.enrolmentCode(), active.enrolmentStatus(),
                "ACTIVE", null, active.programmeName(), active.programmeStructureId(),
                active.currentSemesterId(), active.currentSemesterName(), subjectSummaries);
    }

    public StudentAccessSummary requireEligibleStudent(LmsActor actor) {
        if (!actor.isStudent()) {
            throw LmsApiException.forbidden("This operation is restricted to enrolled students");
        }
        StudentAccessSummary summary = evaluateStudentAccess(actor);
        if (!summary.eligible()) {
            throw LmsApiException.accessDenied("LMS_ACCESS_DENIED", summary.reason());
        }
        return summary;
    }

    public void requireAssignedSubject(StudentAccessSummary access, UUID subjectId) {
        if (subjectId == null) {
            throw LmsApiException.badRequest("subjectId is required");
        }
        boolean assigned = access.mappedSubjects().stream()
                .anyMatch(s -> subjectId.equals(s.subjectId()));
        if (!assigned) {
            throw LmsApiException.accessDenied("SUBJECT_NOT_ASSIGNED",
                    "You are not enrolled in this subject for the current semester");
        }
    }

    @Transactional
    public LmsStudentAccess activateOrSync(LmsActor actor, AccessActivationRequest req) {
        if (!actor.canApproveSlm()) {
            throw LmsApiException.forbidden("Only university/department administrators can manage student LMS access");
        }
        UUID uniId = actor.requireUniversityId();
        // Cross-application validation against authoritative exam-management enrolment record
        academicClient.verifyEnrolmentForUniversity(
                req.enrolmentId(), req.studentId(), req.enrolmentCode(), req.programmeStructureId(),
                actor.bearerToken(), uniId);
        LmsStudentAccess access = accessRepo
                .findByUniversityIdAndStudentIdAndEnrolmentId(uniId, req.studentId(), req.enrolmentId())
                .orElseGet(LmsStudentAccess::new);
        boolean isNew = access.getId() == null;
        if (isNew) {
            access.setUniversityId(uniId);
            access.setStudentId(req.studentId());
            access.setEnrolmentId(req.enrolmentId());
            access.setCreatedBy(actor.userId());
            access.setCreatedAt(Instant.now());
        }
        access.setEnrolmentCode(req.enrolmentCode().trim());
        access.setAdmissionRef(req.admissionRef());
        access.setProgrammeStructureId(req.programmeStructureId());
        access.setSemesterId(req.semesterId());
        access.setAccessStatus("ACTIVE");
        access.setHoldReason(null);
        access.setActivatedBy(actor.userId());
        access.setActivatedAt(Instant.now());
        access.setUpdatedBy(actor.userId());
        access.setUpdatedAt(Instant.now());
        LmsStudentAccess saved = accessRepo.save(access);
        audit.audit(actor, uniId, isNew ? "LMS_ACCESS_ACTIVATED" : "LMS_ACCESS_SYNCED",
                "LMS_STUDENT_ACCESS", saved.getId(), "Enrolment " + saved.getEnrolmentCode());
        audit.notifyUser(uniId, saved.getStudentId(), "LMS_ACCESS_ACTIVATED",
                "LMS Access Activated",
                "Your Learning Management System access for enrolment " + saved.getEnrolmentCode() + " is now active.",
                "LMS_STUDENT_ACCESS", saved.getId());
        return saved;
    }

    @Transactional
    public LmsStudentAccess updateAccessStatus(LmsActor actor, UUID accessId, AccessStatusRequest req) {
        if (!actor.canApproveSlm()) {
            throw LmsApiException.forbidden("Only university/department administrators can change student LMS access status");
        }
        UUID uniId = actor.requireUniversityId();
        String target = req.accessStatus().trim().toUpperCase();
        if (!VALID_ACCESS_STATUSES.contains(target)) {
            throw LmsApiException.badRequest("Invalid accessStatus. Allowed: " + VALID_ACCESS_STATUSES);
        }
        LmsStudentAccess access = accessRepo.findByUniversityIdAndId(uniId, accessId)
                .orElseThrow(() -> LmsApiException.notFound("LMS access record not found"));
        access.setAccessStatus(target);
        access.setHoldReason(req.holdReason());
        access.setUpdatedBy(actor.userId());
        access.setUpdatedAt(Instant.now());
        LmsStudentAccess saved = accessRepo.save(access);
        audit.audit(actor, uniId, "LMS_ACCESS_" + target, "LMS_STUDENT_ACCESS", saved.getId(), req.holdReason());
        return saved;
    }

    public Page<LmsStudentAccess> listAccessRecords(LmsActor actor, Pageable pageable) {
        if (!actor.canViewReports()) {
            throw LmsApiException.forbidden("Not authorised to list LMS access records");
        }
        return accessRepo.findByUniversityId(actor.requireUniversityId(), pageable);
    }
}
