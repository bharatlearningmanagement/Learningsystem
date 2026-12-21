package com.lms.exam.service.impl;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.PaperService;
import com.lms.exam.service.QuestionPublicationVerifier;
import com.lms.exam.service.QuestionBankQuestionProvider;
import com.lms.exam.service.SettingsService;
import com.lms.exam.service.ExamLifecyclePolicy;
import com.lms.exam.service.ExamAccessPolicy;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.lms.exam.entity.ExamAuditLog;
import com.lms.exam.entity.ExamPaperItem;
import com.lms.exam.entity.ExamPaperSnapshot;
import com.lms.exam.entity.ExamPaperRevision;
import com.lms.exam.entity.ExamSettings;
import com.lms.exam.bean.response.PaperValidationResponse;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.entity.ExamStatusHistory;
import com.lms.exam.entity.ExamSection;
import com.lms.exam.entity.ExamSectionRule;
import com.lms.exam.domain.SectionSelectionMode;
import com.lms.exam.entity.ExamSchedule;
import com.lms.exam.entity.Examination;
import com.lms.exam.entity.OutboxEvent;
import com.lms.exam.domain.PaperSnapshotStatus;
import com.lms.exam.domain.ScheduleStatus;
import com.lms.exam.repository.ExamAuditLogRepository;
import com.lms.exam.repository.ExamPaperItemRepository;
import com.lms.exam.repository.ExamPaperSnapshotRepository;
import com.lms.exam.repository.ExamPaperRevisionRepository;
import com.lms.exam.repository.ExamScheduleRepository;
import com.lms.exam.repository.ExamSectionRepository;
import com.lms.exam.repository.ExamSectionRuleRepository;
import com.lms.exam.repository.ExamSettingsRepository;
import com.lms.exam.repository.ExamStatusHistoryRepository;
import com.lms.exam.repository.ExaminationRepository;
import com.lms.exam.repository.OutboxEventRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class PaperServiceImpl implements PaperService {
    private final ExaminationRepository examinations;
    private final ExamSectionRepository sections;
    private final ExamSectionRuleRepository sectionRules;
    private final ExamSettingsRepository settings;
    private final SettingsService settingsService;
    private final ExamLifecyclePolicy lifecycle;
    private final ExamAccessPolicy accessPolicy;
    private final ExamScheduleRepository schedules;
    private final ExamPaperSnapshotRepository snapshots;
    private final ExamPaperRevisionRepository revisions;
    private final ExamPaperItemRepository items;
    private final ExamStatusHistoryRepository statusHistory;
    private final ExamAuditLogRepository auditLogs;
    private final OutboxEventRepository outbox;
    private final QuestionPublicationVerifier questionVerifier;
    private final QuestionBankQuestionProvider questionBank;
    private final ObjectMapper objectMapper;

    public PaperServiceImpl(
            ExaminationRepository examinations,
            ExamSectionRepository sections,
            ExamSectionRuleRepository sectionRules,
            ExamSettingsRepository settings,
            SettingsService settingsService,
            ExamLifecyclePolicy lifecycle,
            ExamAccessPolicy accessPolicy,
            ExamScheduleRepository schedules,
            ExamPaperSnapshotRepository snapshots,
            ExamPaperRevisionRepository revisions,
            ExamPaperItemRepository items,
            ExamStatusHistoryRepository statusHistory,
            ExamAuditLogRepository auditLogs,
            OutboxEventRepository outbox,
            QuestionPublicationVerifier questionVerifier,
            QuestionBankQuestionProvider questionBank,
            ObjectMapper objectMapper) {
        this.examinations = examinations;
        this.sections = sections;
        this.sectionRules = sectionRules;
        this.settings = settings;
        this.settingsService = settingsService;
        this.lifecycle = lifecycle;
        this.accessPolicy = accessPolicy;
        this.schedules = schedules;
        this.snapshots = snapshots;
        this.revisions = revisions;
        this.items = items;
        this.statusHistory = statusHistory;
        this.auditLogs = auditLogs;
        this.outbox = outbox;
        this.questionVerifier = questionVerifier;
        this.questionBank = questionBank;
        this.objectMapper = objectMapper;
    }

    @Override
    public ExamPaperSnapshot createDraft(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = findExam(organisationId, examId, actorId, administrator);
        if (exam.getStatus() != ExamStatus.DRAFT) {
            throw ApiException.conflict("Paper snapshots can only be created for draft examinations");
        }
        int nextVersion = snapshots.findByExamIdOrderByVersionNoDesc(examId).stream()
                .mapToInt(ExamPaperSnapshot::getVersionNo).max().orElse(0) + 1;
        return snapshots.save(ExamPaperSnapshot.create(examId, nextVersion, actorId));
    }

    @Override
    public ExamPaperSnapshot createRevision(UUID organisationId, UUID examId, UUID actorId,
                                            boolean administrator, UUID correlationId) {
        Examination exam = lockedExam(organisationId, examId, actorId, administrator);
        if (exam.getStatus() != ExamStatus.PUBLISHED) {
            throw ApiException.conflict("Only a published examination can have a paper revision");
        }
        if (revisions.existsDraftByExamId(examId)) {
            throw ApiException.conflict("A draft paper revision already exists");
        }
        ExamPaperSnapshot current = snapshots.findByIdAndExamIdAndStatus(
                        exam.getPublishedPaperSnapshotId(), examId, PaperSnapshotStatus.PUBLISHED)
                .orElseThrow(() -> ApiException.conflict("Published question paper not found"));
        int nextVersion = snapshots.findByExamIdOrderByVersionNoDesc(examId).stream()
                .mapToInt(ExamPaperSnapshot::getVersionNo).max().orElse(0) + 1;
        ExamPaperSnapshot revision = ExamPaperSnapshot.create(examId, nextVersion, actorId);
        revision.setSelectionCriteria(current.getSelectionCriteria());
        snapshots.saveAndFlush(revision);
        revisions.save(ExamPaperRevision.create(revision.getId(), examId, current.getId()));
        List<ExamPaperItem> copies = items.findBySnapshotIdOrderBySectionIdAscQuestionSequenceAsc(current.getId())
                .stream().map(item -> ExamPaperItem.create(revision.getId(), examId, item.getSectionId(),
                        item.getQuestionVersionId(), item.getQuestionSequence(), item.getDifficulty(),
                        item.getQuestionType(), item.getMarks(), item.getNegativeMarks())).toList();
        items.saveAllAndFlush(copies);
        auditLogs.save(ExamAuditLog.create(examId, "EXAM_PAPER_REVISION_CREATED", actorId, null,
                objectMapper.createObjectNode().put("sourceSnapshotId", current.getId().toString())
                        .put("snapshotId", revision.getId().toString()), correlationId));
        return revision;
    }

    @Override
    public ExamPaperSnapshot publishRevision(UUID organisationId, UUID examId, UUID snapshotId,
                                             UUID actorId, UUID correlationId) {
        Examination exam = lockedExam(organisationId, examId, actorId, true);
        if (exam.getStatus() != ExamStatus.PUBLISHED) {
            throw ApiException.conflict("Only a published examination can have a paper revision");
        }
        ExamPaperSnapshot revision = snapshots.findLockedByIdAndExamId(snapshotId, examId)
                .orElseThrow(() -> ApiException.notFound("Question paper snapshot"));
        if (revision.getStatus() != PaperSnapshotStatus.DRAFT) {
            throw ApiException.conflict("Only a draft paper revision can be published");
        }
        ExamPaperRevision revisionRecord = revisions.findBySnapshotIdAndExamId(snapshotId, examId)
                .orElseThrow(() -> ApiException.conflict("Snapshot is not a controlled paper revision"));
        if (!revisionRecord.getSourceSnapshotId().equals(exam.getPublishedPaperSnapshotId())) {
            throw ApiException.conflict("Paper revision is based on an outdated published snapshot");
        }
        settingsService.validate(settings.findByExamId(examId)
                .orElseThrow(() -> ApiException.conflict("Examination settings are missing")));
        List<String> errors = paperValidationErrors(exam, revision);
        if (!errors.isEmpty()) throw ApiException.conflict(errors.getFirst());
        List<ExamPaperItem> revisionItems = items.findBySnapshotIdOrderBySectionIdAscQuestionSequenceAsc(snapshotId);
        UUID previousId = exam.getPublishedPaperSnapshotId();
        String hash = contentHash(revisionItems);
        revision.publish(hash);
        snapshots.flush();
        exam.publishPaperRevision(snapshotId);
        auditLogs.save(ExamAuditLog.create(examId, "EXAM_PAPER_REVISION_PUBLISHED", actorId,
                objectMapper.createObjectNode().put("snapshotId", previousId.toString()),
                objectMapper.createObjectNode().put("snapshotId", snapshotId.toString())
                        .put("paperContentHash", hash), correlationId));
        UUID eventId = UUID.randomUUID();
        ObjectNode event = objectMapper.createObjectNode()
                .put("eventId", eventId.toString()).put("eventType", "EXAM_PAPER_REVISED")
                .put("version", 1).put("aggregateId", examId.toString())
                .put("occurredAt", java.time.Instant.now().toString())
                .put("correlationId", correlationId.toString());
        event.set("payload", objectMapper.createObjectNode()
                .put("examId", examId.toString()).put("previousSnapshotId", previousId.toString())
                .put("paperSnapshotId", snapshotId.toString()));
        outbox.save(OutboxEvent.create(eventId, examId, "exam.paper.revised.v1",
                event.toString(), correlationId));
        return revision;
    }

    @Override
    public void discardRevision(UUID organisationId, UUID examId, UUID snapshotId, UUID actorId,
                                boolean administrator, UUID correlationId) {
        Examination exam = lockedExam(organisationId, examId, actorId, administrator);
        if (exam.getStatus() != ExamStatus.PUBLISHED) {
            throw ApiException.conflict("Only a published examination can have a paper revision");
        }
        ExamPaperSnapshot snapshot = snapshots.findLockedByIdAndExamId(snapshotId, examId)
                .orElseThrow(() -> ApiException.notFound("Question paper snapshot"));
        if (snapshot.getStatus() != PaperSnapshotStatus.DRAFT) {
            throw ApiException.conflict("Only draft paper revisions can be discarded");
        }
        ExamPaperRevision revision = revisions.findBySnapshotIdAndExamId(snapshotId, examId)
                .orElseThrow(() -> ApiException.notFound("Paper revision"));
        items.deleteAll(items.findBySnapshotIdOrderBySectionIdAscQuestionSequenceAsc(snapshotId));
        items.flush();
        revisions.delete(revision);
        revisions.flush();
        snapshots.delete(snapshot);
        auditLogs.save(ExamAuditLog.create(examId, "EXAM_PAPER_REVISION_DISCARDED", actorId,
                objectMapper.createObjectNode().put("snapshotId", snapshotId.toString())
                        .put("sourceSnapshotId", revision.getSourceSnapshotId().toString()),
                null, correlationId));
    }

    @Override
    public ExamPaperItem addItem(
            UUID organisationId, UUID examId, UUID snapshotId, UUID actorId,
            boolean administrator, PaperItemCommand command) {
        Examination exam = editableDraft(organisationId, examId, actorId, administrator);
        ExamPaperSnapshot snapshot = findDraftSnapshot(examId, snapshotId);
        requireRevisionForPublishedExam(exam, snapshotId);
        if (sections.findByIdAndExamId(command.sectionId(), examId).isEmpty()) {
            throw ApiException.badRequest("Section does not belong to this examination");
        }
        if (command.sequence() <= 0 || command.marks() == null || command.marks().signum() <= 0
                || command.negativeMarks() != null && command.negativeMarks().signum() < 0) {
            throw ApiException.badRequest("Question sequence and marks must be positive; negative marks cannot be negative");
        }
        if (items.existsBySnapshotIdAndQuestionVersionId(snapshotId, command.questionVersionId())) {
            throw ApiException.conflict("Question version is already present in this paper snapshot");
        }
        try {
            ExamPaperItem saved = items.saveAndFlush(ExamPaperItem.create(snapshotId, exam.getId(), command.sectionId(),
                    command.questionVersionId(), command.sequence(), command.difficulty(),
                    command.questionType(), command.marks(), command.negativeMarks()));
            auditLogs.save(ExamAuditLog.create(examId, "EXAM_PAPER_ITEM_ADDED", actorId, null,
                    objectMapper.createObjectNode().put("snapshotId", snapshotId.toString())
                            .put("questionVersionId", command.questionVersionId().toString())
                            .put("sectionId", command.sectionId().toString()), null));
            return saved;
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("Question order or question version conflicts with an existing paper item");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExamPaperSnapshot> listSnapshots(
            UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        findExam(organisationId, examId, actorId, administrator);
        return snapshots.findByExamIdOrderByVersionNoDesc(examId);
    }

    @Override
    public void removeItem(UUID organisationId, UUID examId, UUID snapshotId, UUID itemId,
                           UUID actorId, boolean administrator) {
        Examination exam = editableDraft(organisationId, examId, actorId, administrator);
        findDraftSnapshot(examId, snapshotId);
        requireRevisionForPublishedExam(exam, snapshotId);
        ExamPaperItem item = items.findById(itemId)
                .filter(paperItem -> paperItem.getSnapshotId().equals(snapshotId)
                        && paperItem.getExamId().equals(examId))
                .orElseThrow(() -> ApiException.notFound("Question paper item"));
        items.delete(item);
        auditLogs.save(ExamAuditLog.create(examId, "EXAM_PAPER_ITEM_REMOVED", actorId,
                objectMapper.createObjectNode().put("questionVersionId", item.getQuestionVersionId().toString())
                        .put("sectionId", item.getSectionId().toString()),
                objectMapper.createObjectNode().put("snapshotId", snapshotId.toString()), null));
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExamPaperItem> preview(
            UUID organisationId, UUID examId, UUID snapshotId, UUID actorId, boolean administrator) {
        findExam(organisationId, examId, actorId, administrator);
        if (snapshots.findByIdAndExamId(snapshotId, examId).isEmpty()) {
            throw ApiException.notFound("Question paper snapshot");
        }
        return items.findBySnapshotIdOrderBySectionIdAscQuestionSequenceAsc(snapshotId);
    }

    @Override
    @Transactional(readOnly = true)
    public PaperValidationResponse validateDraft(
            UUID organisationId, UUID examId, UUID snapshotId, UUID actorId, boolean administrator) {
        Examination exam = findExam(organisationId, examId, actorId, administrator);
        ExamPaperSnapshot snapshot = findDraftSnapshot(examId, snapshotId);
        List<String> errors = paperValidationErrors(exam, snapshot);
        return new PaperValidationResponse(errors.isEmpty(), errors);
    }

    @Override
    @Transactional(readOnly = true)
    public List<QuestionBankQuestionProvider.Question> searchQuestionBank(
            UUID organisationId, UUID examId, UUID actorId, boolean administrator,
            QuestionBankQuestionProvider.Filter filter, String accessToken) {
        findExam(organisationId, examId, actorId, administrator);
        if (filter.size() < 1 || filter.size() > 100) {
            throw ApiException.badRequest("Question Bank search size must be from 1 to 100");
        }
        return questionBank.search(organisationId, filter, accessToken);
    }

    @Override
    public List<ExamPaperItem> autoSelect(
            UUID organisationId, UUID examId, UUID snapshotId, UUID actorId, boolean administrator,
            AutoPaperSelectionCommand command, String accessToken) {
        Examination exam = editableDraft(organisationId, examId, actorId, administrator);
        if (exam.getStatus() != ExamStatus.DRAFT) {
            throw ApiException.conflict("Automatic selection is unavailable for published paper revisions");
        }
        findDraftSnapshot(examId, snapshotId);
        if (sections.findByIdAndExamId(command.sectionId(), examId).isEmpty()) {
            throw ApiException.badRequest("Section does not belong to this examination");
        }
        if (command.questionCount() < 1 || command.questionCount() > 100
                || command.marks() == null || command.marks().signum() <= 0
                || command.negativeMarks() != null && command.negativeMarks().signum() < 0) {
            throw ApiException.badRequest("Question count and marks are outside the allowed range");
        }
        List<ExamPaperItem> currentItems = items.findBySnapshotIdOrderBySectionIdAscQuestionSequenceAsc(snapshotId);
        Set<UUID> alreadySelected = currentItems.stream()
                .map(ExamPaperItem::getQuestionVersionId).collect(java.util.stream.Collectors.toSet());
        int nextSequence = currentItems.stream()
                .filter(item -> item.getSectionId().equals(command.sectionId()))
                .mapToInt(ExamPaperItem::getQuestionSequence).max().orElse(0) + 1;
        var candidates = questionBank.search(organisationId, new QuestionBankQuestionProvider.Filter(
                command.difficulty(), command.categoryId(), command.questionType(), 100), accessToken);
        java.util.Map<UUID, QuestionBankQuestionProvider.Question> uniqueCandidates =
                new java.util.LinkedHashMap<>();
        candidates.stream()
                .filter(question -> !alreadySelected.contains(question.questionVersionId()))
                .forEach(question -> uniqueCandidates.putIfAbsent(question.questionVersionId(), question));
        List<QuestionBankQuestionProvider.Question> eligible =
                new java.util.ArrayList<>(uniqueCandidates.values());
        java.util.Collections.shuffle(eligible);
        List<QuestionBankQuestionProvider.Question> selected = eligible.stream()
                .limit(command.questionCount()).toList();
        if (selected.size() != command.questionCount()) {
            throw ApiException.conflict("Question Bank returned fewer eligible questions than requested");
        }
        List<ExamPaperItem> additions = java.util.stream.IntStream.range(0, selected.size())
                .mapToObj(index -> {
                    var question = selected.get(index);
                    return ExamPaperItem.create(snapshotId, examId, command.sectionId(),
                            question.questionVersionId(), nextSequence + index, question.difficulty(),
                            question.questionType(), command.marks(), command.negativeMarks());
                }).toList();
        try {
            List<ExamPaperItem> saved = items.saveAllAndFlush(additions);
            Map<String, String> filters = new java.util.HashMap<>();
            if (command.difficulty() != null) filters.put("difficulty", command.difficulty().name());
            if (command.categoryId() != null) filters.put("categoryId", command.categoryId().toString());
            if (command.questionType() != null) filters.put("questionType", command.questionType());
            ExamSectionRule rule = sectionRules.findBySectionId(command.sectionId()).orElse(null);
            if (rule == null) {
                rule = ExamSectionRule.create(command.sectionId(), SectionSelectionMode.AUTOMATIC,
                        command.questionCount(), filters);
            } else {
                rule.update(SectionSelectionMode.AUTOMATIC, command.questionCount(), filters);
            }
            sectionRules.saveAndFlush(rule);
            recordSelectionCriteria(snapshots.findByIdAndExamId(snapshotId, examId)
                    .orElseThrow(() -> ApiException.notFound("Question paper snapshot")), command);
            auditLogs.save(ExamAuditLog.create(examId, "EXAM_PAPER_AUTO_SELECTED", actorId, null,
                    objectMapper.createObjectNode().put("snapshotId", snapshotId.toString())
                            .put("sectionId", command.sectionId().toString())
                            .put("questionCount", saved.size())
                            .put("difficulty", command.difficulty() == null ? "ANY" : command.difficulty().name())
                            .put("questionType", command.questionType() == null ? "ANY" : command.questionType()), null));
            return saved;
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("Automatic question selection conflicts with the current paper");
        }
    }

    private void recordSelectionCriteria(ExamPaperSnapshot snapshot, AutoPaperSelectionCommand command) {
        try {
            ObjectNode criteria = snapshot.getSelectionCriteria() == null
                    ? objectMapper.createObjectNode()
                    : (ObjectNode) objectMapper.readTree(snapshot.getSelectionCriteria());
            ArrayNode selections = criteria.has("selections") && criteria.get("selections").isArray()
                    ? (ArrayNode) criteria.get("selections") : objectMapper.createArrayNode();
            ObjectNode selection = objectMapper.createObjectNode()
                    .put("strategy", "AUTOMATIC_FILTERED")
                    .put("sectionId", command.sectionId().toString())
                    .put("questionCount", command.questionCount())
                    .put("marks", command.marks().toPlainString());
            if (command.difficulty() != null) selection.put("difficulty", command.difficulty().name());
            if (command.categoryId() != null) selection.put("categoryId", command.categoryId().toString());
            if (command.questionType() != null) selection.put("questionType", command.questionType());
            if (command.negativeMarks() != null) {
                selection.put("negativeMarks", command.negativeMarks().toPlainString());
            }
            selections.add(selection);
            criteria.set("selections", selections);
            snapshot.setSelectionCriteria(criteria.toString());
        } catch (com.fasterxml.jackson.core.JsonProcessingException exception) {
            throw new IllegalStateException("Stored paper selection criteria are invalid JSON", exception);
        }
    }

    @Override
    public ExamPaperSnapshot publish(UUID organisationId, UUID examId, UUID actorId, UUID correlationId) {
        Examination exam = lockedExam(organisationId, examId, actorId, true);
        lifecycle.validate(exam.getStatus(), ExamStatus.PUBLISHED);
        ExamSettings examSettings = settings.findByExamId(examId)
                .orElseThrow(() -> ApiException.conflict("Examination settings are missing"));
        settingsService.validate(examSettings);
        List<ExamSection> examSections = sections.findByExamIdOrderBySequenceAsc(examId);
        if (examSections.isEmpty()) throw ApiException.conflict("At least one examination section is required");
        if (!schedules.existsByExamIdAndStatusAndEndTimeAfter(
                examId, ScheduleStatus.SCHEDULED, java.time.Instant.now())) {
            throw ApiException.conflict("At least one upcoming or in-progress schedule is required before publication");
        }
        ExamPaperSnapshot snapshot = snapshots.findFirstByExamIdAndStatusOrderByVersionNoDesc(
                        examId, PaperSnapshotStatus.DRAFT)
                .orElseThrow(() -> ApiException.conflict("A draft question paper is required"));
        snapshot = snapshots.findLockedByIdAndExamId(snapshot.getId(), examId)
                .filter(value -> value.getStatus() == PaperSnapshotStatus.DRAFT)
                .orElseThrow(() -> ApiException.conflict("A draft question paper is required"));
        List<String> paperErrors = paperValidationErrors(exam, snapshot);
        if (!paperErrors.isEmpty()) throw ApiException.conflict(paperErrors.getFirst());
        List<ExamPaperItem> paperItems = items.findBySnapshotIdOrderBySectionIdAscQuestionSequenceAsc(snapshot.getId());
        String contentHash = contentHash(paperItems);
        snapshot.publish(contentHash);
        exam.publish(actorId, snapshot.getId());
        statusHistory.save(ExamStatusHistory.create(
                examId, ExamStatus.APPROVED, ExamStatus.PUBLISHED, actorId, "Examination published"));
        auditLogs.save(ExamAuditLog.create(examId, "EXAM_PUBLISHED", actorId, null,
                objectMapper.createObjectNode().put("paperSnapshotId", snapshot.getId().toString())
                        .put("paperContentHash", contentHash), correlationId));
        UUID eventId = UUID.randomUUID();
        ObjectNode event = objectMapper.createObjectNode()
                .put("eventId", eventId.toString())
                .put("eventType", "EXAM_PUBLISHED")
                .put("version", 1)
                .put("aggregateId", examId.toString())
                .put("occurredAt", java.time.Instant.now().toString())
                .put("correlationId", correlationId.toString());
        event.set("payload", objectMapper.createObjectNode()
                .put("examId", examId.toString())
                .put("paperSnapshotId", snapshot.getId().toString())
                .put("status", ExamStatus.PUBLISHED.name()));
        outbox.save(OutboxEvent.create(eventId, examId, "exam.published.v1",
                event.toString(), correlationId));
        return snapshot;
    }

    private List<String> paperValidationErrors(Examination exam, ExamPaperSnapshot snapshot) {
        List<ExamSection> examSections = sections.findByExamIdOrderBySequenceAsc(exam.getId());
        List<ExamPaperItem> paperItems =
                items.findBySnapshotIdOrderBySectionIdAscQuestionSequenceAsc(snapshot.getId());
        java.util.ArrayList<String> errors = new java.util.ArrayList<>();
        if (examSections.isEmpty()) errors.add("At least one examination section is required");
        if (paperItems.isEmpty()) errors.add("Question paper must contain at least one question");
        for (ExamSection section : examSections) {
            if (items.countBySnapshotIdAndSectionId(snapshot.getId(), section.getId()) == 0) {
                errors.add("Section \"" + section.getName() + "\" must contain at least one question");
            }
        }
        var totalMarks = items.totalMarks(snapshot.getId());
        if (exam.getPassingMarks().compareTo(totalMarks) > 0) {
            errors.add("Passing marks cannot exceed total question paper marks");
        }
        for (ExamPaperItem item : paperItems) {
            if (!questionVerifier.isPublishableWithAnswerKey(exam.getOrganisationId(), item.getQuestionVersionId())) {
                errors.add("Question version " + item.getQuestionVersionId()
                        + " is missing or has no correct answer configured");
            }
        }
        return List.copyOf(errors);
    }

    private Examination editableDraft(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = findExam(organisationId, examId, actorId, administrator);
        if (exam.getStatus() != ExamStatus.DRAFT && exam.getStatus() != ExamStatus.PUBLISHED) {
            throw ApiException.conflict("Question papers can only be modified for draft or published examinations");
        }
        return exam;
    }

    private ExamPaperSnapshot findDraftSnapshot(UUID examId, UUID snapshotId) {
        ExamPaperSnapshot snapshot = snapshots.findByIdAndExamId(snapshotId, examId)
                .orElseThrow(() -> ApiException.notFound("Question paper snapshot"));
        if (snapshot.getStatus() != PaperSnapshotStatus.DRAFT) {
            throw ApiException.conflict("Published question paper snapshots are immutable");
        }

        return snapshot;
    }

    private void requireRevisionForPublishedExam(Examination exam, UUID snapshotId) {
        if (exam.getStatus() == ExamStatus.PUBLISHED
                && revisions.findBySnapshotIdAndExamId(snapshotId, exam.getId()).isEmpty()) {
            throw ApiException.conflict("Snapshot is not a controlled paper revision");
        }
    }

    private Examination findExam(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
        accessPolicy.requireAccess(exam, actorId, administrator);
        return exam;
    }

    private Examination lockedExam(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = examinations.findLockedById(examId)
                .filter(value -> value.getOrganisationId().equals(organisationId))
                .orElseThrow(() -> ApiException.notFound("Examination"));
        accessPolicy.requireAccess(exam, actorId, administrator);
        return exam;
    }

    private String contentHash(List<ExamPaperItem> paperItems) {
        String canonical = paperItems.stream()
                .map(item -> item.getSectionId() + ":" + item.getQuestionSequence() + ":"
                        + item.getQuestionVersionId() + ":" + item.getMarks().toPlainString() + ":"
                        + item.getNegativeMarks().toPlainString() + ":"
                        + (item.getDifficulty() == null ? "" : item.getDifficulty().name()) + ":"
                        + (item.getQuestionType() == null ? "" : item.getQuestionType()))
                .reduce((first, second) -> first + "\n" + second)
                .orElseThrow();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is required by the Java runtime", exception);
        }
    }
}
