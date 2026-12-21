package com.lms.exam.service;

import com.lms.exam.domain.ExamStatus;
import com.lms.exam.entity.Examination;
import com.lms.exam.domain.ExamType;
import com.lms.exam.domain.ExamMode;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.UUID;

public interface ExaminationService {
    Examination create(UUID organisationId, UUID actorId, CreateExamCommand command);

    Examination update(UUID organisationId, UUID examId, UUID actorId, boolean administrator,
                       long expectedVersion, UpdateExamCommand command);

    Examination get(UUID organisationId, UUID examId, UUID actorId, boolean administrator);

    Page<Examination> search(UUID organisationId, UUID actorId, boolean administrator,
                             ExamStatus status, UUID categoryId, ExamType type, ExamMode mode,
                             String query, Pageable pageable);

    void delete(UUID organisationId, UUID examId, UUID actorId, boolean administrator);
    Examination publishResults(
            UUID organisationId, UUID examId, UUID actorId, boolean administrator, UUID correlationId);

    Examination transition(
            UUID organisationId, UUID examId, UUID actorId, UUID correlationId,
            boolean administrator, ExamStatus target, String reason);

    record CreateExamCommand(
            String code,
            String name,
            String description,
            UUID categoryId,
            ExamType type,
            ExamMode mode,
            int durationMinutes,
            BigDecimal passingMarks,
            BigDecimal passingPercentage,
            String instructions) {
    }

    record UpdateExamCommand(
            String code,
            String name,
            String description,
            UUID categoryId,
            ExamType type,
            ExamMode mode,
            int durationMinutes,
            BigDecimal passingMarks,
            BigDecimal passingPercentage,
            String instructions) {
    }
}
