package com.lms.exam.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lms.exam.application.ApiException;
import com.lms.exam.service.SectionService;
import com.lms.exam.entity.ExamSection;
import com.lms.exam.entity.ExamAuditLog;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.entity.Examination;
import com.lms.exam.repository.ExamSectionRepository;
import com.lms.exam.repository.ExaminationRepository;
import com.lms.exam.repository.ExamPaperItemRepository;
import com.lms.exam.repository.ExamPaperSnapshotRepository;
import com.lms.exam.repository.ExamAuditLogRepository;
import com.lms.exam.repository.ExamSectionRuleRepository;
import com.lms.exam.entity.ExamSectionRule;
import com.lms.exam.domain.PaperSnapshotStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.UUID;

@Service
@Transactional
public class SectionServiceImpl implements SectionService {
    private final ExamSectionRepository sections;
    private final ExaminationRepository examinations;
    private final ExamPaperItemRepository paperItems;
    private final ExamPaperSnapshotRepository snapshots;
    private final ExamAuditLogRepository auditLogs;
    private final ExamSectionRuleRepository sectionRules;
    private final ObjectMapper objectMapper;

    public SectionServiceImpl(ExamSectionRepository sections, ExaminationRepository examinations,
                              ExamPaperItemRepository paperItems, ExamPaperSnapshotRepository snapshots,
                              ExamAuditLogRepository auditLogs, ExamSectionRuleRepository sectionRules,
                              ObjectMapper objectMapper) {
        this.sections = sections;
        this.examinations = examinations;
        this.paperItems = paperItems;
        this.snapshots = snapshots;
        this.auditLogs = auditLogs;
        this.sectionRules = sectionRules;
        this.objectMapper = objectMapper;
    }

    @Override
    public ExamSection create(UUID organisationId, UUID examId, UUID actorId,
                              boolean administrator, SectionCommand command) {
        Examination exam = editableExam(organisationId, examId, actorId, administrator);
        try {
            ExamSection saved = sections.saveAndFlush(ExamSection.create(exam.getId(), command.name().trim(),
                    command.description(), command.sequence(), command.durationMinutes(),
                    command.negativeMarking()));
            auditLogs.save(ExamAuditLog.create(examId, "EXAM_SECTION_CREATED", actorId,
                    null, sectionValues(saved), null));
            return saved;
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("Section sequence number is already in use");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<ExamSection> list(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        editableOrReadableExam(organisationId, examId, actorId, administrator);
        return sections.findByExamIdOrderBySequenceAsc(examId);
    }

    @Override
    @Transactional(readOnly = true)
    public ExamSection get(UUID organisationId, UUID examId, UUID sectionId, UUID actorId, boolean administrator) {
        editableOrReadableExam(organisationId, examId, actorId, administrator);
        return sections.findByIdAndExamId(sectionId, examId)
                .orElseThrow(() -> ApiException.notFound("Examination section"));
    }

    @Override
    public ExamSection update(UUID organisationId, UUID examId, UUID sectionId, UUID actorId,
                              boolean administrator, SectionCommand command) {
        editableExam(organisationId, examId, actorId, administrator);
        ExamSection section = sections.findByIdAndExamId(sectionId, examId)
                .orElseThrow(() -> ApiException.notFound("Examination section"));
        ObjectNode oldValues = sectionValues(section);
        section.update(command.name().trim(), command.description(), command.sequence(),
                command.durationMinutes(), command.negativeMarking());
        try {
            sections.flush();
            auditLogs.save(ExamAuditLog.create(examId, "EXAM_SECTION_UPDATED", actorId,
                    oldValues, sectionValues(section), null));
            return section;
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("Section sequence number is already in use");
        }
    }

    @Override
    public void delete(UUID organisationId, UUID examId, UUID sectionId, UUID actorId, boolean administrator) {
        editableExam(organisationId, examId, actorId, administrator);
        ExamSection section = sections.findByIdAndExamId(sectionId, examId)
                .orElseThrow(() -> ApiException.notFound("Examination section"));
        sectionRules.findBySectionId(sectionId).ifPresent(rule -> {
            auditLogs.save(ExamAuditLog.create(examId, "EXAM_SECTION_RULE_DELETED", actorId,
                    sectionRuleValues(rule), null, null));
            sectionRules.delete(rule);
        });
        auditLogs.save(ExamAuditLog.create(examId, "EXAM_SECTION_DELETED", actorId,
                sectionValues(section), null, null));
        try {
            sections.delete(section);
            sections.flush();
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("Section has question-paper references and cannot be deleted");
        }
    }

    @Override
    public void reorder(UUID organisationId, UUID examId, UUID actorId,
                        boolean administrator, List<UUID> sectionIds) {
        editableExam(organisationId, examId, actorId, administrator);
        List<ExamSection> existing = sections.findByExamIdOrderBySequenceAsc(examId);
        if (sectionIds.size() != existing.size() || new HashSet<>(sectionIds).size() != sectionIds.size()
                || !new HashSet<>(sectionIds).equals(existing.stream().map(ExamSection::getId)
                .collect(java.util.stream.Collectors.toSet()))) {
            throw ApiException.badRequest("sectionIds must contain every section exactly once");
        }
        java.util.Map<UUID, ExamSection> byId = existing.stream()
                .collect(java.util.stream.Collectors.toMap(ExamSection::getId, section -> section));
        ArrayNode oldValues = objectMapper.createArrayNode();
        existing.forEach(section -> oldValues.add(objectMapper.createObjectNode()
                .put("sectionId", section.getId().toString()).put("sequence", section.getSequence())));
        for (int i = 0; i < sectionIds.size(); i++) {
            ExamSection section = byId.get(sectionIds.get(i));
            section.update(section.getName(), section.getDescription(), i + 1,
                    section.getDurationMinutes(), section.isNegativeMarking());
        }
        sections.flush();
        ArrayNode newValues = objectMapper.createArrayNode();
        for (int i = 0; i < sectionIds.size(); i++) {
            newValues.add(objectMapper.createObjectNode()
                    .put("sectionId", sectionIds.get(i).toString()).put("sequence", i + 1));
        }
        ObjectNode oldOrder = objectMapper.createObjectNode().set("sections", oldValues);
        ObjectNode newOrder = objectMapper.createObjectNode().set("sections", newValues);
        auditLogs.save(ExamAuditLog.create(examId, "EXAM_SECTIONS_REORDERED", actorId,
                oldOrder, newOrder, null));
    }

    @Override
    @Transactional(readOnly = true)
    public SectionSummary summary(UUID organisationId, UUID examId, UUID sectionId,
                                  UUID actorId, boolean administrator) {
        Examination exam = editableOrReadableExam(organisationId, examId, actorId, administrator);
        ExamSection section = sections.findByIdAndExamId(sectionId, examId)
                .orElseThrow(() -> ApiException.notFound("Examination section"));
        PaperSnapshotStatus paperStatus = exam.getStatus() == ExamStatus.PUBLISHED
                || exam.getStatus() == ExamStatus.CLOSED || exam.getStatus() == ExamStatus.CANCELLED
                || exam.getStatus() == ExamStatus.ARCHIVED
                ? PaperSnapshotStatus.PUBLISHED : PaperSnapshotStatus.DRAFT;
        return snapshots.findFirstByExamIdAndStatusOrderByVersionNoDesc(examId, paperStatus)
                .map(snapshot -> new SectionSummary(section,
                        paperItems.countBySnapshotIdAndSectionId(snapshot.getId(), sectionId),
                        paperItems.totalMarksBySection(snapshot.getId(), sectionId)))
                .orElseGet(() -> new SectionSummary(section, 0, java.math.BigDecimal.ZERO));
    }

    @Override
    @Transactional(readOnly = true)
    public List<SectionSummary> summaries(UUID organisationId, UUID examId,
                                          UUID actorId, boolean administrator) {
        Examination exam = editableOrReadableExam(organisationId, examId, actorId, administrator);
        List<ExamSection> examSections = sections.findByExamIdOrderBySequenceAsc(examId);
        PaperSnapshotStatus paperStatus = exam.getStatus() == ExamStatus.PUBLISHED
                || exam.getStatus() == ExamStatus.CLOSED || exam.getStatus() == ExamStatus.CANCELLED
                || exam.getStatus() == ExamStatus.ARCHIVED
                ? PaperSnapshotStatus.PUBLISHED : PaperSnapshotStatus.DRAFT;
        var snapshot = snapshots.findFirstByExamIdAndStatusOrderByVersionNoDesc(examId, paperStatus);
        if (snapshot.isEmpty()) {
            return examSections.stream()
                    .map(section -> new SectionSummary(section, 0, java.math.BigDecimal.ZERO)).toList();
        }
        java.util.Map<UUID, ExamPaperItemRepository.SectionPaperTotals> totals = paperItems
                .sectionTotals(snapshot.get().getId()).stream()
                .collect(java.util.stream.Collectors.toMap(
                        ExamPaperItemRepository.SectionPaperTotals::getSectionId, value -> value));
        return examSections.stream().map(section -> {
            var value = totals.get(section.getId());
            return value == null
                    ? new SectionSummary(section, 0, java.math.BigDecimal.ZERO)
                    : new SectionSummary(section, value.getQuestionCount(), value.getTotalMarks());
        }).toList();
    }

    private Examination editableExam(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = findExam(organisationId, examId);
        if (!administrator && !exam.getCreatedBy().equals(actorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorised to manage this examination");
        }
        if (exam.getStatus() != ExamStatus.DRAFT) {
            throw ApiException.conflict("Only draft examinations can have sections modified");
        }
        return exam;
    }

    private Examination editableOrReadableExam(
            UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = findExam(organisationId, examId);
        if (!administrator && !exam.getCreatedBy().equals(actorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorised to access this examination");
        }
        return exam;
    }

    private Examination findExam(UUID organisationId, UUID examId) {
        return examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
    }

    private ObjectNode sectionValues(ExamSection section) {
        ObjectNode values = objectMapper.createObjectNode()
                .put("sectionId", section.getId().toString())
                .put("name", section.getName())
                .put("sequence", section.getSequence())
                .put("negativeMarking", section.isNegativeMarking());
        if (section.getDescription() != null) values.put("description", section.getDescription());
        if (section.getDurationMinutes() != null) values.put("durationMinutes", section.getDurationMinutes());
        return values;
    }

    private ObjectNode sectionRuleValues(ExamSectionRule rule) {
        ObjectNode values = objectMapper.createObjectNode()
                .put("ruleId", rule.getId().toString())
                .put("sectionId", rule.getSectionId().toString())
                .put("selectionMode", rule.getSelectionMode().name())
                .put("targetQuestionCount", rule.getTargetQuestionCount());
        values.set("filterCriteria", objectMapper.valueToTree(rule.getFilterCriteria()));
        return values;
    }
}
