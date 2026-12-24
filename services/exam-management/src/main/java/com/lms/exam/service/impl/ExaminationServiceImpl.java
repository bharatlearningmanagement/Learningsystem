package com.lms.exam.service.impl;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.ExaminationService;
import com.lms.exam.service.ExamLifecyclePolicy;
import com.lms.exam.service.ExamAccessPolicy;
import com.lms.exam.service.WorkflowNotificationService;
import com.lms.exam.entity.ExamExaminerDelegation;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lms.exam.entity.ExamCategory;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.entity.ExamStatusHistory;
import com.lms.exam.entity.ExamSettings;
import com.lms.exam.entity.ExamAuditLog;
import com.lms.exam.domain.AttemptStatus;
import com.lms.exam.domain.GradingStatus;
import com.lms.exam.entity.Examination;
import com.lms.exam.entity.OutboxEvent;
import com.lms.exam.repository.ExamCategoryRepository;
import com.lms.exam.repository.ExamStatusHistoryRepository;
import com.lms.exam.repository.ExaminationRepository;
import com.lms.exam.repository.ExamSettingsRepository;
import com.lms.exam.repository.ExamAuditLogRepository;
import com.lms.exam.repository.OutboxEventRepository;
import com.lms.exam.repository.ExamAttemptRepository;
import com.lms.exam.tenantmanagement.context.TenantContextHolder;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional
public class ExaminationServiceImpl implements ExaminationService {
    private final ExaminationRepository examinations;
    private final ExamCategoryRepository categories;
    private final ExamStatusHistoryRepository history;
    private final ExamSettingsRepository settings;
    private final ExamAuditLogRepository auditLogs;
    private final OutboxEventRepository outbox;
    private final ObjectMapper objectMapper;
    private final ExamAttemptRepository attempts;
    private final ExamLifecyclePolicy lifecycle;
    private final ExamAccessPolicy accessPolicy;
    private final WorkflowNotificationService notifications;

    public ExaminationServiceImpl(
            ExaminationRepository examinations,
            ExamCategoryRepository categories,
            ExamStatusHistoryRepository history,
            ExamSettingsRepository settings,
            ExamAuditLogRepository auditLogs,
            OutboxEventRepository outbox,
            ObjectMapper objectMapper,
            ExamAttemptRepository attempts,
            ExamLifecyclePolicy lifecycle,
            ExamAccessPolicy accessPolicy,
            WorkflowNotificationService notifications) {
        this.examinations = examinations;
        this.categories = categories;
        this.history = history;
        this.settings = settings;
        this.auditLogs = auditLogs;
        this.outbox = outbox;
        this.objectMapper = objectMapper;
        this.attempts = attempts;
        this.lifecycle = lifecycle;
        this.accessPolicy = accessPolicy;
        this.notifications = notifications;
    }

    @Override
    public Examination create(UUID organisationId, UUID actorId, CreateExamCommand command) {
        ExamCategory category = findCategory(command.categoryId());
        Examination exam = Examination.create(
                organisationId, actorId, command.code().trim(), command.name().trim(),
                command.description(), category, command.type(), command.mode(), command.durationMinutes(),
                command.passingMarks(), command.passingPercentage(), sanitize(command.instructions()));
        UUID currentUniversityId = TenantContextHolder.currentUniversityId();
        if (currentUniversityId != null) {
            exam.assignUniversity(currentUniversityId);
        }
        Examination saved;
        try {
            saved = examinations.saveAndFlush(exam);
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("An examination with this code already exists in the organisation");
        }
        settings.save(ExamSettings.defaults(saved.getId()));
        auditLogs.save(ExamAuditLog.create(saved.getId(), "EXAM_CREATED", actorId, null,
                objectMapper.createObjectNode()
                        .put("code", saved.getCode())
                        .put("name", saved.getName())
                        .put("categoryId", saved.getCategory().getId().toString()),
                null));
        return saved;
    }

    @Override
    public Examination update(
            UUID organisationId, UUID examId, UUID actorId, boolean administrator,
            long expectedVersion, UpdateExamCommand command) {
        Examination exam = get(organisationId, examId, actorId, administrator);
        if (exam.getStatus() != ExamStatus.DRAFT) {
            throw ApiException.conflict("Only draft examinations can be edited");
        }
        if (exam.getVersion() != expectedVersion) {
            throw ApiException.conflict("Examination was updated by another request; reload and retry");
        }
        exam.update(command.code().trim(), command.name().trim(), command.description(),
                findCategory(command.categoryId()), command.type(), command.mode(),
                command.durationMinutes(), command.passingMarks(), command.passingPercentage(),
                sanitize(command.instructions()));
        try {
            examinations.flush();
        } catch (ObjectOptimisticLockingFailureException exception) {
            throw ApiException.conflict("Examination was updated by another request; reload and retry");
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("An examination with this code already exists in the organisation");
        }
        auditLogs.save(ExamAuditLog.create(examId, "EXAM_UPDATED", actorId, null,
                objectMapper.createObjectNode()
                        .put("code", exam.getCode())
                        .put("name", exam.getName())
                        .put("version", exam.getVersion()),
                null));
        return exam;
    }

    @Override
    @Transactional(readOnly = true)
    public Examination get(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
        accessPolicy.requireAccess(exam, actorId, administrator);
        return exam;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<Examination> search(
            UUID organisationId, UUID actorId, boolean administrator,
            ExamStatus status, UUID categoryId, com.lms.exam.domain.ExamType type,
            com.lms.exam.domain.ExamMode mode, String query, Pageable pageable) {
        Specification<Examination> specification = (root, criteria, builder) ->
                builder.equal(root.get("organisationId"), organisationId);
        var tenantCtx = TenantContextHolder.get().orElse(null);
        if (tenantCtx != null && tenantCtx.universityId() != null) {
            UUID activeUniversityId = tenantCtx.universityId();
            specification = specification.and((root, criteria, builder) ->
                    builder.equal(root.get("universityId"), activeUniversityId));
        }
        if (!administrator) {
            boolean examiner = accessPolicy.isAuthenticatedExaminer(actorId);
            specification = specification.and((root, criteria, builder) -> {
                var owner = builder.equal(root.get("createdBy"), actorId);
                if (!examiner) return owner;
                var subquery = criteria.subquery(UUID.class);
                var delegation = subquery.from(ExamExaminerDelegation.class);
                subquery.select(delegation.get("examId"))
                        .where(builder.equal(delegation.get("examinerId"), actorId));
                return builder.or(owner, root.get("id").in(subquery));
            });
        }
        if (status != null) {
            specification = specification.and((root, criteria, builder) ->
                    builder.equal(root.get("status"), status));
        }
        if (categoryId != null) {
            specification = specification.and((root, criteria, builder) ->
                    builder.equal(root.get("category").get("id"), categoryId));
        }
        if (type != null) {
            specification = specification.and((root, criteria, builder) ->
                    builder.equal(root.get("type"), type));
        }
        if (mode != null) {
            specification = specification.and((root, criteria, builder) ->
                    builder.equal(root.get("mode"), mode));
        }
        if (query != null && !query.isBlank()) {
            String pattern = "%" + query.trim().toLowerCase(java.util.Locale.ROOT) + "%";
            specification = specification.and((root, criteria, builder) ->
                    builder.or(builder.like(builder.lower(root.get("name")), pattern),
                            builder.like(builder.lower(root.get("code")), pattern)));
        }
        return examinations.findAll(specification, pageable);
    }

    @Override
    public void delete(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = examinations.findLockedByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
        accessPolicy.requireAccess(exam, actorId, administrator);
        if (exam.getStatus() != ExamStatus.DRAFT) {
            throw ApiException.conflict("Only draft examinations can be deleted");
        }
        exam.deleteDraft();
        auditLogs.save(ExamAuditLog.create(examId, "EXAM_DELETED", actorId, null,
                objectMapper.createObjectNode()
                        .put("examId", examId.toString())
                        .put("code", exam.getCode())
                        .put("name", exam.getName()),
                null));
        examinations.flush();
    }

    @Override
    public Examination publishResults(
            UUID organisationId, UUID examId, UUID actorId, boolean administrator, UUID correlationId) {
        Examination exam = examinations.findLockedByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
        accessPolicy.requireAccess(exam, actorId, administrator);
        if (exam.getStatus() != ExamStatus.CLOSED) {
            throw ApiException.conflict("Results can only be published after the examination is closed");
        }
        if (exam.getResultsPublishedAt() != null) {
            throw ApiException.conflict("Examination results have already been published");
        }
        long pendingGrades = attempts.countByExamIdAndStatusAndGradingStatus(
                examId, AttemptStatus.SUBMITTED, GradingStatus.PENDING);
        long activeAttempts = attempts.countByExamIdAndStatus(examId, AttemptStatus.IN_PROGRESS);
        if (pendingGrades > 0 || activeAttempts > 0) {
            throw ApiException.conflict(
                    "Results cannot be published while attempts are active or submitted attempts are still being graded");
        }
        java.time.Instant releasedAt = java.time.Instant.now();
        exam.publishResults(releasedAt);
        ObjectNode values = objectMapper.createObjectNode().put("publishedAt", releasedAt.toString());
        auditLogs.save(ExamAuditLog.create(examId, "EXAM_RESULTS_PUBLISHED", actorId,
                null, values, correlationId));
        return exam;
    }

    @Override
    public Examination transition(
            UUID organisationId, UUID examId, UUID actorId, UUID correlationId,
            boolean administrator, ExamStatus target, String reason) {
        Examination exam = examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
        accessPolicy.requireAccess(exam, actorId, administrator);
        if (target == ExamStatus.PUBLISHED) {
            throw ApiException.badRequest("Publishing requires the dedicated publication workflow");
        }
        if (exam.getStatus() == ExamStatus.APPROVED && target == ExamStatus.DRAFT && !administrator) {
            throw new ApiException(org.springframework.http.HttpStatus.FORBIDDEN,
                    "Only an administrator can withdraw an approved examination");
        }
        lifecycle.validate(exam.getStatus(), target);
        ExamStatus previous = exam.getStatus();
        exam.transition(target, actorId, reason);
        history.save(ExamStatusHistory.create(exam.getId(), previous, target, actorId, reason));
        ObjectNode afterValues = objectMapper.createObjectNode().put("status", target.name());
        if (reason != null && !reason.isBlank()) {
            afterValues.put("reason", reason.trim());
        }
        auditLogs.save(ExamAuditLog.create(examId, "EXAM_STATUS_CHANGED", actorId,
                objectMapper.createObjectNode().put("status", previous.name()),
                afterValues, correlationId));
        if (target == ExamStatus.CLOSED || target == ExamStatus.CANCELLED) {
            UUID eventId = UUID.randomUUID();
            String eventType = target == ExamStatus.CLOSED ? "exam.closed.v1" : "exam.cancelled.v1";
            ObjectNode event = objectMapper.createObjectNode()
                    .put("eventId", eventId.toString())
                    .put("eventType", target == ExamStatus.CLOSED ? "EXAM_CLOSED" : "EXAM_CANCELLED")
                    .put("version", 1)
                    .put("aggregateId", examId.toString())
                    .put("occurredAt", java.time.Instant.now().toString())
                    .put("correlationId", correlationId.toString());
            event.set("payload", objectMapper.createObjectNode()
                    .put("examId", examId.toString()).put("status", target.name()));
            outbox.save(OutboxEvent.create(eventId, examId, eventType, event.toString(), correlationId));
        }
        String eventNote = (reason == null || reason.isBlank()) ? "" : " Comments: " + reason.trim();
        switch (target) {
            case READY_FOR_REVIEW -> notifications.notifyEvent(
                    organisationId, exam.getUniversityId(), null, "EXAM_CONTROLLER",
                    "SUBMITTED", "EXAMINATION", exam.getId(), exam.getName(),
                    "Examination submitted for review: " + exam.getName(),
                    "Examination " + exam.getCode() + " is ready for review and approval." + eventNote,
                    exam.getCreatedBy(), actorId, actorId);
            case APPROVED -> notifications.notifyEvent(
                    organisationId, exam.getUniversityId(), exam.getCreatedBy(), null,
                    "APPROVED", "EXAMINATION", exam.getId(), exam.getName(),
                    "Examination approved: " + exam.getName(),
                    "Examination " + exam.getCode() + " has been approved." + eventNote,
                    exam.getCreatedBy(), exam.getSubmittedBy(), actorId);
            case DRAFT -> notifications.notifyEvent(
                    organisationId, exam.getUniversityId(),
                    exam.getSubmittedBy() != null ? exam.getSubmittedBy() : exam.getCreatedBy(), null,
                    "RETURNED", "EXAMINATION", exam.getId(), exam.getName(),
                    "Examination returned to draft: " + exam.getName(),
                    "Examination " + exam.getCode() + " was returned for correction." + eventNote,
                    exam.getCreatedBy(), exam.getSubmittedBy(), actorId);
            case CANCELLED -> notifications.notifyEvent(
                    organisationId, exam.getUniversityId(), exam.getCreatedBy(), null,
                    "CANCELLED", "EXAMINATION", exam.getId(), exam.getName(),
                    "Examination cancelled: " + exam.getName(),
                    "Examination " + exam.getCode() + " has been cancelled." + eventNote,
                    exam.getCreatedBy(), exam.getSubmittedBy(), actorId);
            default -> {}
        }
        return exam;
    }

    private ExamCategory findCategory(UUID id) {
        ExamCategory category = categories.findById(id)
                .orElseThrow(() -> ApiException.notFound("Examination category"));
        if (!category.isActive()) throw ApiException.conflict("Examination category is inactive");
        return category;
    }

    private String sanitize(String html) {
        return html == null ? null : Jsoup.clean(html, Safelist.basic());
    }

}
