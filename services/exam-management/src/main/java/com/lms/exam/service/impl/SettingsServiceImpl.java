package com.lms.exam.service.impl;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lms.exam.application.ApiException;
import com.lms.exam.service.SettingsService;
import com.lms.exam.service.ExamAccessPolicy;
import com.lms.exam.entity.ExamSettings;
import com.lms.exam.entity.ExamAuditLog;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.entity.Examination;
import com.lms.exam.domain.LateEntryPolicy;
import com.lms.exam.repository.ExamAuditLogRepository;
import com.lms.exam.repository.ExamSettingsRepository;
import com.lms.exam.repository.ExaminationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional
public class SettingsServiceImpl implements SettingsService {
    private final ExamSettingsRepository settings;
    private final ExaminationRepository examinations;
    private final ExamAuditLogRepository auditLogs;
    private final ObjectMapper objectMapper;
    private final ExamAccessPolicy accessPolicy;

    public SettingsServiceImpl(
            ExamSettingsRepository settings, ExaminationRepository examinations,
            ExamAuditLogRepository auditLogs, ObjectMapper objectMapper, ExamAccessPolicy accessPolicy) {
        this.settings = settings;
        this.examinations = examinations;
        this.auditLogs = auditLogs;
        this.objectMapper = objectMapper;
        this.accessPolicy = accessPolicy;
    }

    @Override
    @Transactional(readOnly = true)
    public ExamSettings get(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        findExam(organisationId, examId, actorId, administrator);
        return settings.findByExamId(examId).orElseThrow(() -> ApiException.notFound("Examination settings"));
    }

    @Override
    public ExamSettings update(UUID organisationId, UUID examId, UUID actorId,
                               boolean administrator, SettingsCommand command) {
        Examination exam = findExam(organisationId, examId, actorId, administrator);
        if (exam.getStatus() != ExamStatus.DRAFT) {
            throw ApiException.conflict("Settings cannot be changed after examination approval");
        }
        validate(command);
        ExamSettings entity = settings.findByExamId(examId)
                .orElseThrow(() -> ApiException.notFound("Examination settings"));
        ObjectNode oldValues = values(entity);
        entity.update(command.shuffleQuestions(), command.shuffleOptions(), command.negativeMarking(),
                command.allowBackNavigation(), command.allowMarkForReview(), command.autoSubmit(),
                command.maxAttempts(), command.webcamRequired(), command.screenSharingRequired(),
                command.tabChangeMonitoring(), command.resultVisibility(), command.lateEntryPolicy(),
                command.lateEntryGraceMinutes(), command.sessionRecoveryPolicy());
        auditLogs.save(ExamAuditLog.create(examId, "EXAM_SETTINGS_UPDATED", actorId,
                oldValues, values(entity), null));
        return entity;
    }

    @Override
    public void validate(SettingsCommand command) {
        if (command.maxAttempts() < 1) throw ApiException.badRequest("maxAttempts must be positive");
        if (command.lateEntryGraceMinutes() < 0) {
            throw ApiException.badRequest("lateEntryGraceMinutes cannot be negative");
        }
        if (command.lateEntryPolicy() == LateEntryPolicy.ALLOW_WITH_GRACE
                && command.lateEntryGraceMinutes() == 0) {
            throw ApiException.badRequest("ALLOW_WITH_GRACE requires a positive grace period");
        }
        if (command.lateEntryPolicy() != LateEntryPolicy.ALLOW_WITH_GRACE
                && command.lateEntryGraceMinutes() != 0) {
            throw ApiException.badRequest("Grace minutes may only be set with ALLOW_WITH_GRACE");
        }
    }

    @Override
    public void validate(ExamSettings entity) {
        validate(new SettingsCommand(entity.isShuffleQuestions(), entity.isShuffleOptions(),
                entity.isNegativeMarking(), entity.isAllowBackNavigation(), entity.isAllowMarkForReview(),
                entity.isAutoSubmit(), entity.getMaxAttempts(), entity.isWebcamRequired(),
                entity.isScreenSharingRequired(), entity.isTabChangeMonitoring(), entity.getResultVisibility(),
                entity.getLateEntryPolicy(), entity.getLateEntryGraceMinutes(), entity.getSessionRecoveryPolicy()));
    }

    @Override
    @Transactional(readOnly = true)
    public void validateForExam(UUID organisationId, UUID examId, UUID actorId,
                                boolean administrator, SettingsCommand command) {
        findExam(organisationId, examId, actorId, administrator);
        validate(command);
    }

    private Examination findExam(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
        accessPolicy.requireAccess(exam, actorId, administrator);
        return exam;
    }

    private ObjectNode values(ExamSettings entity) {
        return objectMapper.createObjectNode()
                .put("shuffleQuestions", entity.isShuffleQuestions())
                .put("shuffleOptions", entity.isShuffleOptions())
                .put("negativeMarking", entity.isNegativeMarking())
                .put("allowBackNavigation", entity.isAllowBackNavigation())
                .put("allowMarkForReview", entity.isAllowMarkForReview())
                .put("autoSubmit", entity.isAutoSubmit())
                .put("maxAttempts", entity.getMaxAttempts())
                .put("webcamRequired", entity.isWebcamRequired())
                .put("screenSharingRequired", entity.isScreenSharingRequired())
                .put("tabChangeMonitoring", entity.isTabChangeMonitoring())
                .put("resultVisibility", entity.getResultVisibility().name())
                .put("lateEntryPolicy", entity.getLateEntryPolicy().name())
                .put("lateEntryGraceMinutes", entity.getLateEntryGraceMinutes())
                .put("sessionRecoveryPolicy", entity.getSessionRecoveryPolicy().name());
    }
}
