package com.lms.exam.service.impl;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.ExaminationService;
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
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.EnumMap;
import java.util.Map;
import java.util.UUID;

@Service
@Transactional
public class ExaminationServiceImpl implements ExaminationService {
    private static final Map<ExamStatus, ExamStatus[]> TRANSITIONS = transitions();

    private final ExaminationRepository examinations;
    private final ExamCategoryRepository categories;
    private final ExamStatusHistoryRepository history;
    private final ExamSettingsRepository settings;
    private final ExamAuditLogRepository auditLogs;
    private final OutboxEventRepository outbox;
    private final ObjectMapper objectMapper;
    private final ExamAttemptRepository attempts;

    public ExaminationServiceImpl(
            ExaminationRepository examinations,
            ExamCategoryRepository categories,
            ExamStatusHistoryRepository history,
            ExamSettingsRepository settings,
            ExamAuditLogRepository auditLogs,
            OutboxEventRepository outbox,
            ObjectMapper objectMapper,
            ExamAttemptRepository attempts) {
        this.examinations = examinations;
        this.categories = categories;
        this.history = history;
        this.settings = settings;
        this.auditLogs = auditLogs;
        this.outbox = outbox;
        this.objectMapper = objectMapper;
        this.attempts = attempts;
    }

    @Override
    public Examination create(UUID organisationId, UUID actorId, CreateExamCommand command) {
        ExamCategory category = findCategory(command.categoryId());
        Examination exam = Examination.create(
                organisationId, actorId, command.code().trim(), command.name().trim(),
                command.description(), category, command.type(), command.mode(), command.durationMinutes(),
                command.passingMarks(), command.passingPercentage(), sanitize(command.instructions()));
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
            UUID organisationId, UUID examId, UUID actorId, long expectedVersion, UpdateExamCommand command) {
        Examination exam = get(organisationId, examId, actorId);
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
    public Examination get(UUID organisationId, UUID examId, UUID actorId) {
        Examination exam = examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
        ensureOwnerOrThrow(exam, actorId);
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
        if (!administrator) {
            specification = specification.and((root, criteria, builder) ->
                    builder.equal(root.get("createdBy"), actorId));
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
        Examination exam = examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
        if (!administrator) ensureOwnerOrThrow(exam, actorId);
        if (exam.getStatus() != ExamStatus.DRAFT) {
            throw ApiException.conflict("Only draft examinations can be deleted");
        }
        auditLogs.save(ExamAuditLog.create(null, "EXAM_DELETED", actorId, null,
                objectMapper.createObjectNode()
                        .put("examId", examId.toString())
                        .put("code", exam.getCode())
                        .put("name", exam.getName()),
                null));
        try {
            examinations.delete(exam);
            examinations.flush();
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("Examination has related records and cannot be deleted");
        }
    }

    @Override
    public Examination publishResults(
            UUID organisationId, UUID examId, UUID actorId, boolean administrator, UUID correlationId) {
        Examination exam = examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
        if (!administrator) ensureOwnerOrThrow(exam, actorId);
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
        if (!administrator) ensureOwnerOrThrow(exam, actorId);
        if (target == ExamStatus.PUBLISHED) {
            throw ApiException.badRequest("Publishing requires the dedicated publication workflow");
        }
        ExamStatus[] allowed = TRANSITIONS.get(exam.getStatus());
        if (allowed == null || !java.util.Arrays.asList(allowed).contains(target)) {
            throw ApiException.conflict("Invalid examination transition: " + exam.getStatus() + " -> " + target);
        }
        ExamStatus previous = exam.getStatus();
        exam.transition(target, actorId);
        history.save(ExamStatusHistory.create(exam.getId(), previous, target, actorId, reason));
        auditLogs.save(ExamAuditLog.create(examId, "EXAM_STATUS_CHANGED", actorId,
                objectMapper.createObjectNode().put("status", previous.name()),
                objectMapper.createObjectNode().put("status", target.name()), correlationId));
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
        return exam;
    }

    private ExamCategory findCategory(UUID id) {
        ExamCategory category = categories.findById(id)
                .orElseThrow(() -> ApiException.notFound("Examination category"));
        if (!category.isActive()) throw ApiException.conflict("Examination category is inactive");
        return category;
    }

    private void ensureOwnerOrThrow(Examination exam, UUID actorId) {
        if (!exam.getCreatedBy().equals(actorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorised to access this examination");
        }
    }

    private String sanitize(String html) {
        return html == null ? null : Jsoup.clean(html, Safelist.basic());
    }

    private static Map<ExamStatus, ExamStatus[]> transitions() {
        Map<ExamStatus, ExamStatus[]> map = new EnumMap<>(ExamStatus.class);
        map.put(ExamStatus.DRAFT, new ExamStatus[]{ExamStatus.READY_FOR_REVIEW});
        map.put(ExamStatus.READY_FOR_REVIEW, new ExamStatus[]{ExamStatus.APPROVED, ExamStatus.DRAFT});
        map.put(ExamStatus.PUBLISHED, new ExamStatus[]{ExamStatus.CLOSED, ExamStatus.CANCELLED});
        map.put(ExamStatus.CLOSED, new ExamStatus[]{ExamStatus.ARCHIVED});
        return Map.copyOf(map);
    }
}
