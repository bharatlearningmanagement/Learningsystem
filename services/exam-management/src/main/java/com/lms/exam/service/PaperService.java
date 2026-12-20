package com.lms.exam.service;

import com.lms.exam.entity.ExamPaperItem;
import com.lms.exam.entity.ExamPaperSnapshot;
import com.lms.exam.domain.QuestionDifficulty;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface PaperService {
    ExamPaperSnapshot createDraft(UUID organisationId, UUID examId, UUID actorId, boolean administrator);
    ExamPaperItem addItem(
            UUID organisationId, UUID examId, UUID snapshotId, UUID actorId,
            boolean administrator, PaperItemCommand command);
    void removeItem(UUID organisationId, UUID examId, UUID snapshotId, UUID itemId,
                    UUID actorId, boolean administrator);
    List<ExamPaperItem> preview(UUID organisationId, UUID examId, UUID snapshotId,
                                UUID actorId, boolean administrator);
    ExamPaperSnapshot publish(UUID organisationId, UUID examId, UUID actorId, UUID correlationId);

    record PaperItemCommand(
            UUID sectionId, UUID questionVersionId, int sequence,
            QuestionDifficulty difficulty, String questionType, BigDecimal marks, BigDecimal negativeMarks) {
    }
}
