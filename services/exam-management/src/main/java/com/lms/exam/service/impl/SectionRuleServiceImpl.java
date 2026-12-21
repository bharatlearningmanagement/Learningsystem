package com.lms.exam.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lms.exam.bean.request.SectionRuleRequest;
import com.lms.exam.bean.response.SectionRuleResponse;
import com.lms.exam.application.ApiException;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.domain.SectionSelectionMode;
import com.lms.exam.entity.ExamAuditLog;
import com.lms.exam.entity.ExamSection;
import com.lms.exam.entity.ExamSectionRule;
import com.lms.exam.entity.Examination;
import com.lms.exam.repository.ExamAuditLogRepository;
import com.lms.exam.repository.ExamSectionRepository;
import com.lms.exam.repository.ExamSectionRuleRepository;
import com.lms.exam.repository.ExaminationRepository;
import com.lms.exam.service.SectionRuleService;
import com.lms.exam.service.ExamAccessPolicy;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class SectionRuleServiceImpl implements SectionRuleService {
    private static final Set<String> ALLOWED_FILTERS = Set.of("difficulty", "categoryId", "questionType");

    private final ExaminationRepository examinations;
    private final ExamSectionRepository sections;
    private final ExamSectionRuleRepository rules;
    private final ExamAuditLogRepository auditLogs;
    private final ObjectMapper objectMapper;
    private final ExamAccessPolicy accessPolicy;

    public SectionRuleServiceImpl(
            ExaminationRepository examinations,
            ExamSectionRepository sections,
            ExamSectionRuleRepository rules,
            ExamAuditLogRepository auditLogs,
            ObjectMapper objectMapper,
            ExamAccessPolicy accessPolicy) {
        this.examinations = examinations;
        this.sections = sections;
        this.rules = rules;
        this.auditLogs = auditLogs;
        this.objectMapper = objectMapper;
        this.accessPolicy = accessPolicy;
    }

    @Override
    @Transactional(readOnly = true)
    public SectionRuleResponse get(
            UUID organisationId, UUID examId, UUID sectionId, UUID actorId, boolean administrator) {
        findSection(organisationId, examId, sectionId, actorId, administrator);
        return rules.findBySectionId(sectionId)
                .map(this::response)
                .orElseGet(() -> new SectionRuleResponse(
                        null, sectionId, SectionSelectionMode.MANUAL, 0, Map.of(), null));
    }

    @Override
    public SectionRuleResponse update(
            UUID organisationId, UUID examId, UUID sectionId, UUID actorId,
            boolean administrator, SectionRuleRequest request) {
        Examination exam = findExam(organisationId, examId, actorId, administrator);
        if (exam.getStatus() != ExamStatus.DRAFT) {
            throw ApiException.conflict("Section rules cannot be changed after examination approval");
        }
        findSection(organisationId, examId, sectionId, actorId, administrator);
        validate(request);

        ExamSectionRule rule = rules.findBySectionId(sectionId).orElse(null);
        ObjectNode oldValues = rule == null ? null : toJson(rule);
        if (rule == null) {
            rule = ExamSectionRule.create(
                    sectionId, request.selectionMode(), request.targetQuestionCount(), request.filterCriteria());
        } else {
            rule.update(request.selectionMode(), request.targetQuestionCount(), request.filterCriteria());
        }
        try {
            ExamSectionRule saved = rules.saveAndFlush(rule);
            auditLogs.save(ExamAuditLog.create(examId, "EXAM_SECTION_RULE_UPDATED", actorId,
                    oldValues, toJson(saved), null));
            return response(saved);
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("Section selection rule conflicts with an existing update");
        }
    }

    private void validate(SectionRuleRequest request) {
        if (request.filterCriteria() == null) {
            throw ApiException.badRequest("filterCriteria is required");
        }
        if (!ALLOWED_FILTERS.containsAll(request.filterCriteria().keySet())) {
            throw ApiException.badRequest("filterCriteria supports only difficulty, categoryId and questionType");
        }
        if (request.selectionMode() == SectionSelectionMode.MANUAL) {
            if (request.targetQuestionCount() != 0 || !request.filterCriteria().isEmpty()) {
                throw ApiException.badRequest("Manual selection rules must have zero target questions and no filters");
            }
            return;
        }
        if (request.targetQuestionCount() < 1) {
            throw ApiException.badRequest("Automatic selection requires a positive target question count");
        }
        String difficulty = request.filterCriteria().get("difficulty");
        if (difficulty != null && !Set.of("EASY", "MEDIUM", "HARD").contains(difficulty)) {
            throw ApiException.badRequest("difficulty must be EASY, MEDIUM, or HARD");
        }
        String categoryId = request.filterCriteria().get("categoryId");
        if (categoryId != null) {
            try {
                UUID.fromString(categoryId);
            } catch (IllegalArgumentException exception) {
                throw ApiException.badRequest("categoryId must be a UUID");
            }
        }
        String questionType = request.filterCriteria().get("questionType");
        if (questionType != null && (questionType.isBlank() || questionType.length() > 30)) {
            throw ApiException.badRequest("questionType must contain 1 to 30 characters");
        }
    }

    private ExamSection findSection(
            UUID organisationId, UUID examId, UUID sectionId, UUID actorId, boolean administrator) {
        findExam(organisationId, examId, actorId, administrator);
        return sections.findByIdAndExamId(sectionId, examId)
                .orElseThrow(() -> ApiException.notFound("Examination section"));
    }

    private Examination findExam(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
        accessPolicy.requireAccess(exam, actorId, administrator);
        return exam;
    }

    private ObjectNode toJson(ExamSectionRule rule) {
        ObjectNode values = objectMapper.createObjectNode()
                .put("selectionMode", rule.getSelectionMode().name())
                .put("targetQuestionCount", rule.getTargetQuestionCount());
        values.set("filterCriteria", objectMapper.valueToTree(rule.getFilterCriteria()));
        return values;
    }

    private SectionRuleResponse response(ExamSectionRule rule) {
        return new SectionRuleResponse(rule.getId(), rule.getSectionId(), rule.getSelectionMode(),
                rule.getTargetQuestionCount(), rule.getFilterCriteria(), rule.getUpdatedAt());
    }
}
