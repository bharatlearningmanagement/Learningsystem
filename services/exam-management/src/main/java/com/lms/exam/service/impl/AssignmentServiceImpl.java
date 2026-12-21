package com.lms.exam.service.impl;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.AssignmentService;
import com.lms.exam.service.ExamAccessPolicy;
import com.lms.exam.service.CandidateEligibilityVerifier;
import com.lms.exam.service.CandidateGroupMemberProvider;
import com.lms.exam.domain.AssignmentStatus;
import com.lms.exam.entity.ExamAssignment;
import com.lms.exam.entity.ExamAssignmentHistory;
import com.lms.exam.entity.ExamAuditLog;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.entity.Examination;
import com.lms.exam.entity.OutboxEvent;
import com.lms.exam.repository.ExamAssignmentHistoryRepository;
import com.lms.exam.repository.ExamAuditLogRepository;
import com.lms.exam.repository.ExamAssignmentRepository;
import com.lms.exam.repository.ExaminationRepository;
import com.lms.exam.repository.OutboxEventRepository;
import com.lms.exam.repository.ExamSettingsRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class AssignmentServiceImpl implements AssignmentService {
    private final ExamAssignmentRepository assignments;
    private final ExamAssignmentHistoryRepository history;
    private final ExamAuditLogRepository auditLogs;
    private final ExaminationRepository examinations;
    private final CandidateEligibilityVerifier candidateVerifier;
    private final CandidateGroupMemberProvider candidateGroupMemberProvider;
    private final ExamSettingsRepository settings;
    private final OutboxEventRepository outbox;
    private final ObjectMapper objectMapper;
    private final ExamAccessPolicy accessPolicy;

    public AssignmentServiceImpl(ExamAssignmentRepository assignments,
                                 ExamAssignmentHistoryRepository history,
                                 ExamAuditLogRepository auditLogs,
                                 ExaminationRepository examinations,
                                 CandidateEligibilityVerifier candidateVerifier,
                                 CandidateGroupMemberProvider candidateGroupMemberProvider,
                                 ExamSettingsRepository settings,
                                 OutboxEventRepository outbox,
                                 ObjectMapper objectMapper,
                                 ExamAccessPolicy accessPolicy) {
        this.assignments = assignments;
        this.history = history;
        this.auditLogs = auditLogs;
        this.examinations = examinations;
        this.candidateVerifier = candidateVerifier;
        this.candidateGroupMemberProvider = candidateGroupMemberProvider;
        this.settings = settings;
        this.outbox = outbox;
        this.objectMapper = objectMapper;
        this.accessPolicy = accessPolicy;
    }

    @Override
    public ExamAssignment assign(UUID organisationId, UUID examId, UUID actorId,
                                 boolean administrator, UUID candidateId, int maxAttempts,
                                 String accessToken, UUID correlationId) {
        validateAssignmentRequest(organisationId, examId, actorId, administrator, maxAttempts);
        if (!candidateVerifier.isEligible(candidateId, accessToken)) {
            throw ApiException.badRequest("Candidate does not exist or is not eligible");
        }
        if (assignments.existsByExamIdAndCandidateIdAndStatus(examId, candidateId, AssignmentStatus.ASSIGNED)) {
            throw ApiException.conflict("Candidate already has an active assignment for this examination");
        }
        ExamAssignment assignment;
        try {
            assignment = assignments.saveAndFlush(
                    ExamAssignment.create(examId, candidateId, maxAttempts, actorId));
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("Candidate already has an active assignment for this examination");
        }
        history.save(ExamAssignmentHistory.create(assignment.getId(), null,
                AssignmentStatus.ASSIGNED, actorId, "Assigned to examination"));
        auditLogs.save(ExamAuditLog.create(examId, "EXAM_ASSIGNMENT_CREATED", actorId, null,
                objectMapper.createObjectNode().put("assignmentId", assignment.getId().toString())
                        .put("candidateId", candidateId.toString())
                        .put("maxAttempts", maxAttempts), correlationId));
        outbox.save(assignmentEvent(assignment, actorId, correlationId));
        return assignment;
    }

    @Override
    public BulkAssignmentResult bulkAssign(UUID organisationId, UUID examId, UUID actorId,
                                           boolean administrator, List<UUID> candidateIds,
                                           int maxAttempts, String accessToken, UUID correlationId) {
        validateAssignmentRequest(organisationId, examId, actorId, administrator, maxAttempts);
        return persistBulkAssignments(examId, actorId, candidateIds, maxAttempts,
                accessToken, correlationId, true);
    }

    private BulkAssignmentResult persistBulkAssignments(
            UUID examId, UUID actorId, List<UUID> candidateIds, int maxAttempts,
            String accessToken, UUID correlationId, boolean verifyEligibility) {
        Set<UUID> seen = new HashSet<>();
        List<ExamAssignment> eligibleAssignments = new ArrayList<>();
        List<BulkAssignmentResult.Rejection> rejected = new ArrayList<>();
        for (UUID candidateId : candidateIds) {
            if (!seen.add(candidateId)) {
                rejected.add(new BulkAssignmentResult.Rejection(candidateId,
                        "Candidate appears more than once in this request"));
            } else if (verifyEligibility && !candidateVerifier.isEligible(candidateId, accessToken)) {
                rejected.add(new BulkAssignmentResult.Rejection(candidateId,
                        "Candidate does not exist or is not eligible"));
            } else if (assignments.existsByExamIdAndCandidateIdAndStatus(
                    examId, candidateId, AssignmentStatus.ASSIGNED)) {
                rejected.add(new BulkAssignmentResult.Rejection(candidateId,
                        "Candidate already has an active assignment for this examination"));
            } else {
                eligibleAssignments.add(ExamAssignment.create(examId, candidateId, maxAttempts, actorId));
            }
        }

        if (eligibleAssignments.isEmpty()) {
            return new BulkAssignmentResult(List.of(), List.copyOf(rejected));
        }
        List<ExamAssignment> savedAssignments;
        try {
            savedAssignments = assignments.saveAll(eligibleAssignments);
            assignments.flush();
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict(
                    "Bulk assignment could not be completed because an assignment already exists; no assignments were created");
        }
        history.saveAll(savedAssignments.stream()
                .map(assignment -> ExamAssignmentHistory.create(assignment.getId(), null,
                        AssignmentStatus.ASSIGNED, actorId, "Bulk assigned to examination"))
                .toList());
        auditLogs.saveAll(savedAssignments.stream()
                .map(assignment -> ExamAuditLog.create(examId, "EXAM_ASSIGNMENT_CREATED", actorId, null,
                        objectMapper.createObjectNode().put("assignmentId", assignment.getId().toString())
                                .put("candidateId", assignment.getCandidateId().toString())
                                .put("maxAttempts", assignment.getMaxAttempts()), correlationId))
                .toList());
        outbox.saveAll(savedAssignments.stream()
                .map(assignment -> assignmentEvent(assignment, actorId, correlationId))
                .toList());
        return new BulkAssignmentResult(List.copyOf(savedAssignments), List.copyOf(rejected));
    }

    @Override
    public BulkAssignmentResult assignGroup(
            UUID organisationId, UUID examId, UUID actorId, boolean administrator,
            UUID groupId, int maxAttempts, String accessToken, UUID correlationId) {
        validateAssignmentRequest(organisationId, examId, actorId, administrator, maxAttempts);
        List<UUID> candidateIds = candidateGroupMemberProvider.members(groupId, accessToken);
        if (candidateIds.isEmpty()) {
            throw ApiException.badRequest("Candidate group has no active students");
        }
        if (candidateIds.size() > 500) {
            throw ApiException.badRequest("Candidate groups may contain at most 500 students for assignment");
        }
        return persistBulkAssignments(examId, actorId, candidateIds, maxAttempts,
                accessToken, correlationId, false);
    }

    @Override
    public ExamAssignment cancel(
            UUID organisationId, UUID examId, UUID assignmentId, UUID actorId,
            boolean administrator, UUID correlationId, String reason) {
        Examination exam = findExam(organisationId, examId, actorId, administrator);
        if (exam.getStatus() != ExamStatus.APPROVED && exam.getStatus() != ExamStatus.PUBLISHED) {
            throw ApiException.conflict("Assignments can only be cancelled for approved or published examinations");
        }
        ExamAssignment assignment = assignments.findByIdAndExamId(assignmentId, examId)
                .orElseThrow(() -> ApiException.notFound("Examination assignment"));
        if (assignment.getStatus() != AssignmentStatus.ASSIGNED) {
            throw ApiException.conflict("Only active candidate assignments can be cancelled");
        }
        assignment.changeStatus(AssignmentStatus.CANCELLED);
        history.save(ExamAssignmentHistory.create(assignmentId, AssignmentStatus.ASSIGNED,
                AssignmentStatus.CANCELLED, actorId,
                reason == null || reason.isBlank() ? "Cancelled from examination management" : reason.trim()));
        auditLogs.save(ExamAuditLog.create(examId, "EXAM_ASSIGNMENT_CANCELLED", actorId,
                objectMapper.createObjectNode().put("assignmentStatus", AssignmentStatus.ASSIGNED.name()),
                objectMapper.createObjectNode().put("assignmentStatus", AssignmentStatus.CANCELLED.name())
                        .put("assignmentId", assignmentId.toString()),
                correlationId));
        return assignment;
    }

    private void validateAssignmentRequest(
            UUID organisationId, UUID examId, UUID actorId, boolean administrator, int maxAttempts) {
        Examination exam = findExam(organisationId, examId, actorId, administrator);
        if (exam.getStatus() != ExamStatus.APPROVED && exam.getStatus() != ExamStatus.PUBLISHED) {
            throw ApiException.conflict("Candidates may only be assigned to approved or published examinations");
        }
        if (maxAttempts < 1) throw ApiException.badRequest("maxAttempts must be positive");
        int configuredMaxAttempts = settings.findByExamId(examId)
                .orElseThrow(() -> ApiException.conflict("Examination settings are missing"))
                .getMaxAttempts();
        if (maxAttempts > configuredMaxAttempts) {
            throw ApiException.badRequest("maxAttempts cannot exceed the examination's configured maximum");
        }
    }

    private OutboxEvent assignmentEvent(ExamAssignment assignment, UUID actorId, UUID correlationId) {
        UUID eventId = UUID.randomUUID();
        ObjectNode event = objectMapper.createObjectNode()
                .put("eventId", eventId.toString())
                .put("eventType", "EXAM_ASSIGNMENT_CREATED")
                .put("version", 1)
                .put("aggregateId", assignment.getExamId().toString())
                .put("occurredAt", java.time.Instant.now().toString())
                .put("correlationId", correlationId.toString());
        event.set("payload", objectMapper.createObjectNode()
                .put("assignmentId", assignment.getId().toString())
                .put("examId", assignment.getExamId().toString())
                .put("candidateId", assignment.getCandidateId().toString())
                .put("status", assignment.getStatus().name())
                .put("maxAttempts", assignment.getMaxAttempts())
                .put("assignedBy", actorId.toString()));
        return OutboxEvent.create(eventId, assignment.getExamId(),
                "exam.assignment.created.v1", event.toString(), correlationId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExamAssignment> list(
            UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        findExam(organisationId, examId, actorId, administrator);
        return assignments.findByExamIdOrderByAssignedAtDesc(examId);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ExamAssignment> list(
            UUID organisationId, UUID examId, UUID actorId, boolean administrator, Pageable pageable) {
        findExam(organisationId, examId, actorId, administrator);
        return assignments.findByExamIdOrderByAssignedAtDesc(examId, pageable);
    }

    private Examination findExam(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
        accessPolicy.requireAccess(exam, actorId, administrator);
        return exam;
    }
}
