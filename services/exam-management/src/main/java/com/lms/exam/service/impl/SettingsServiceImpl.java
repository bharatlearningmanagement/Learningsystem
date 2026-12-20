package com.lms.exam.service.impl;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.SettingsService;
import com.lms.exam.entity.ExamSettings;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.entity.Examination;
import com.lms.exam.domain.LateEntryPolicy;
import com.lms.exam.repository.ExamSettingsRepository;
import com.lms.exam.repository.ExaminationRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
@Transactional
public class SettingsServiceImpl implements SettingsService {
    private final ExamSettingsRepository settings;
    private final ExaminationRepository examinations;

    public SettingsServiceImpl(ExamSettingsRepository settings, ExaminationRepository examinations) {
        this.settings = settings;
        this.examinations = examinations;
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
        entity.update(command.shuffleQuestions(), command.shuffleOptions(), command.negativeMarking(),
                command.allowBackNavigation(), command.allowMarkForReview(), command.autoSubmit(),
                command.maxAttempts(), command.webcamRequired(), command.screenSharingRequired(),
                command.tabChangeMonitoring(), command.resultVisibility(), command.lateEntryPolicy(),
                command.lateEntryGraceMinutes(), command.sessionRecoveryPolicy());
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

    private Examination findExam(UUID organisationId, UUID examId, UUID actorId, boolean administrator) {
        Examination exam = examinations.findByIdAndOrganisationId(examId, organisationId)
                .orElseThrow(() -> ApiException.notFound("Examination"));
        if (!administrator && !exam.getCreatedBy().equals(actorId)) {
            throw new ApiException(HttpStatus.FORBIDDEN, "You are not authorised to access this examination");
        }
        return exam;
    }
}
