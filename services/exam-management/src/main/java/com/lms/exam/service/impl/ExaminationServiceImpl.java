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
import com.lms.exam.entity.Examination;
import com.lms.exam.entity.OutboxEvent;
import com.lms.exam.repository.ExamCategoryRepository;
import com.lms.exam.repository.ExamStatusHistoryRepository;
import com.lms.exam.repository.ExaminationRepository;
import com.lms.exam.repository.ExamSettingsRepository;
import com.lms.exam.repository.ExamAuditLogRepository;
import com.lms.exam.repository.OutboxEventRepository;
import org.jsoup.Jsoup;
import org.jsoup.safety.Safelist;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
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

    public ExaminationServiceImpl(
            ExaminationRepository examinations,
            ExamCategoryRepository categories,
            ExamStatusHistoryRepository history,
            ExamSettingsRepository settings,
            ExamAuditLogRepository auditLogs,
            OutboxEventRepository outbox,
            ObjectMapper objectMapper) {
        this.examinations = examinations;
        this.categories = categories;
        this.history = history;
        this.settings = settings;
        this.auditLogs = auditLogs;
        this.outbox = outbox;
        this.objectMapper = objectMapper;
    }

    @Override
    public Examination create(UUID organisationId, UUID actorId, CreateExamCommand command) {
        ExamCategory category = findCategory(command.categoryId());
        Examination exam = Examination.create(
                organisationId, actorId, command.code().trim(), command.name().trim(),
                command.description(), category, command.type(), command.mode(), command.durationMinutes(),
                command.passingMarks(), command.passingPercentage(), sanitize(command.instructions()));
        try {
            Examination saved = examinations.saveAndFlush(exam);
            settings.save(ExamSettings.defaults(saved.getId()));
            return saved;
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("An examination with this code already exists in the organisation");
        }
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
            return exam;
        } catch (ObjectOptimisticLockingFailureException exception) {
            throw ApiException.conflict("Examination was updated by another request; reload and retry");
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("An examination with this code already exists in the organisation");
        }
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
            UUID organisationId, UUID actorId, boolean administrator, ExamStatus status, Pageable pageable) {
        if (administrator) {
            return status == null
                    ? examinations.findByOrganisationId(organisationId, pageable)
                    : examinations.findByOrganisationIdAndStatus(organisationId, status, pageable);
        }
        return status == null
                ? examinations.findByOrganisationIdAndCreatedBy(organisationId, actorId, pageable)
                : examinations.findByOrganisationIdAndCreatedByAndStatus(
                        organisationId, actorId, status, pageable);
    }

    @Override
    public void delete(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
        if (!administrator) ensureOwnerOrThrow(exam, actorId);
        if (exam.getStatus() != ExamStatus.DRAFT) {
            throw ApiException.conflict("Only draft examinations can be deleted");
        }
        try {
            examinations.delete(exam);
            examinations.flush();
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("Examination has related records and cannot be deleted");
        }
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
