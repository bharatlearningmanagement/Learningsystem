package com.lms.exam.service.impl;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.PaperService;
import com.lms.exam.service.QuestionPublicationVerifier;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lms.exam.entity.ExamAuditLog;
import com.lms.exam.entity.ExamPaperItem;
import com.lms.exam.entity.ExamPaperSnapshot;
import com.lms.exam.entity.ExamSettings;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.entity.ExamStatusHistory;
import com.lms.exam.entity.ExamSection;
import com.lms.exam.entity.ExamSchedule;
import com.lms.exam.entity.Examination;
import com.lms.exam.entity.OutboxEvent;
import com.lms.exam.domain.PaperSnapshotStatus;
import com.lms.exam.domain.ScheduleStatus;
import com.lms.exam.repository.ExamAuditLogRepository;
import com.lms.exam.repository.ExamPaperItemRepository;
import com.lms.exam.repository.ExamPaperSnapshotRepository;
import com.lms.exam.repository.ExamScheduleRepository;
import com.lms.exam.repository.ExamSectionRepository;
import com.lms.exam.repository.ExamSettingsRepository;
import com.lms.exam.repository.ExamStatusHistoryRepository;
import com.lms.exam.repository.ExaminationRepository;
import com.lms.exam.repository.OutboxEventRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class PaperServiceImpl implements PaperService {
    private final ExaminationRepository examinations;
    private final ExamSectionRepository sections;
    private final ExamSettingsRepository settings;
    private final ExamScheduleRepository schedules;
    private final ExamPaperSnapshotRepository snapshots;
    private final ExamPaperItemRepository items;
    private final ExamStatusHistoryRepository statusHistory;
    private final ExamAuditLogRepository auditLogs;
    private final OutboxEventRepository outbox;
    private final QuestionPublicationVerifier questionVerifier;
    private final ObjectMapper objectMapper;

    public PaperServiceImpl(
            ExaminationRepository examinations,
            ExamSectionRepository sections,
            ExamSettingsRepository settings,
            ExamScheduleRepository schedules,
            ExamPaperSnapshotRepository snapshots,
            ExamPaperItemRepository items,
            ExamStatusHistoryRepository statusHistory,
            ExamAuditLogRepository auditLogs,
            OutboxEventRepository outbox,
            QuestionPublicationVerifier questionVerifier,
            ObjectMapper objectMapper) {
        this.examinations = examinations;
        this.sections = sections;
        this.settings = settings;
        this.schedules = schedules;
        this.snapshots = snapshots;
        this.items = items;
        this.statusHistory = statusHistory;
        this.auditLogs = auditLogs;
        this.outbox = outbox;
        this.questionVerifier = questionVerifier;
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
    public ExamPaperItem addItem(
            UUID organisationId, UUID examId, UUID snapshotId, UUID actorId,
            boolean administrator, PaperItemCommand command) {
        Examination exam = editableDraft(organisationId, examId, actorId, administrator);
        ExamPaperSnapshot snapshot = findDraftSnapshot(examId, snapshotId);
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
            return items.saveAndFlush(ExamPaperItem.create(snapshotId, exam.getId(), command.sectionId(),
                    command.questionVersionId(), command.sequence(), command.difficulty(),
                    command.questionType(), command.marks(), command.negativeMarks()));
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("Question order or question version conflicts with an existing paper item");
        }
    }

    @Override
    public void removeItem(UUID organisationId, UUID examId, UUID snapshotId, UUID itemId,
                           UUID actorId, boolean administrator) {
        editableDraft(organisationId, examId, actorId, administrator);
        findDraftSnapshot(examId, snapshotId);
        ExamPaperItem item = items.findById(itemId)
                .filter(paperItem -> paperItem.getSnapshotId().equals(snapshotId)
                        && paperItem.getExamId().equals(examId))
                .orElseThrow(() -> ApiException.notFound("Question paper item"));
        items.delete(item);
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
    public ExamPaperSnapshot publish(UUID organisationId, UUID examId, UUID actorId, UUID correlationId) {
        Examination exam = findExam(organisationId, examId, actorId, true);
        if (exam.getStatus() != ExamStatus.APPROVED) {
            throw ApiException.conflict("Only approved examinations can be published");
        }
        ExamSettings examSettings = settings.findByExamId(examId)
                .orElseThrow(() -> ApiException.conflict("Examination settings are missing"));
        List<ExamSection> examSections = sections.findByExamIdOrderBySequenceAsc(examId);
        if (examSections.isEmpty()) throw ApiException.conflict("At least one examination section is required");
        if (!schedules.existsByExamIdAndStatus(examId, ScheduleStatus.SCHEDULED)) {
            throw ApiException.conflict("At least one active schedule is required before publication");
        }
        ExamPaperSnapshot snapshot = snapshots.findFirstByExamIdAndStatusOrderByVersionNoDesc(
                        examId, PaperSnapshotStatus.DRAFT)
                .orElseThrow(() -> ApiException.conflict("A draft question paper is required"));
        List<ExamPaperItem> paperItems = items.findBySnapshotIdOrderBySectionIdAscQuestionSequenceAsc(snapshot.getId());
        if (paperItems.isEmpty()) throw ApiException.conflict("Question paper must contain at least one question");
        for (ExamSection section : examSections) {
            if (items.countBySnapshotIdAndSectionId(snapshot.getId(), section.getId()) == 0) {
                throw ApiException.conflict("Every examination section must contain at least one question");
            }
        }
        var totalMarks = items.totalMarks(snapshot.getId());
        if (exam.getPassingMarks().compareTo(totalMarks) > 0) {
            throw ApiException.conflict("Passing marks cannot exceed total question paper marks");
        }
        if (examSettings.getMaxAttempts() < 1) {
            throw ApiException.conflict("Examination settings are invalid");
        }
        for (ExamPaperItem item : paperItems) {
            if (!questionVerifier.isPublishableWithAnswerKey(item.getQuestionVersionId())) {
                throw ApiException.conflict(
                        "A question version is missing or has no correct answer configured");
            }
        }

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

    private Examination editableDraft(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = findExam(organisationId, examId, actorId, administrator);
        if (exam.getStatus() != ExamStatus.DRAFT) {
            throw ApiException.conflict("Only draft examinations can have question papers modified");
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

    private Examination findExam(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
        if (!administrator && !exam.getCreatedBy().equals(actorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorised to access this examination");
        }
        return exam;
    }

    private String contentHash(List<ExamPaperItem> paperItems) {
        String canonical = paperItems.stream()
                .map(item -> item.getSectionId() + ":" + item.getQuestionSequence() + ":"
                        + item.getQuestionVersionId() + ":" + item.getMarks().toPlainString() + ":"
                        + item.getNegativeMarks().toPlainString())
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
