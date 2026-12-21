package com.lms.exam.service;

import com.lms.exam.entity.ExamPaperItem;
import com.lms.exam.entity.ExamPaperSnapshot;
import com.lms.exam.domain.QuestionDifficulty;
import com.lms.exam.service.QuestionBankQuestionProvider.Question;
import com.lms.exam.bean.response.PaperValidationResponse;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface PaperService {
    ExamPaperSnapshot createDraft(UUID organisationId, UUID examId, UUID actorId, boolean administrator);
    ExamPaperSnapshot createRevision(UUID organisationId, UUID examId, UUID actorId, boolean administrator,
                                     UUID correlationId);
    ExamPaperSnapshot publishRevision(UUID organisationId, UUID examId, UUID snapshotId,
                                      UUID actorId, UUID correlationId);
    void discardRevision(UUID organisationId, UUID examId, UUID snapshotId, UUID actorId,
                         boolean administrator, UUID correlationId);
    ExamPaperItem addItem(
            UUID organisationId, UUID examId, UUID snapshotId, UUID actorId,
            boolean administrator, PaperItemCommand command);
    List<ExamPaperSnapshot> listSnapshots(
            UUID organisationId, UUID examId, UUID actorId, boolean administrator);
    void removeItem(UUID organisationId, UUID examId, UUID snapshotId, UUID itemId,
                    UUID actorId, boolean administrator);
    List<ExamPaperItem> preview(UUID organisationId, UUID examId, UUID snapshotId,
                                UUID actorId, boolean administrator);
    PaperValidationResponse validateDraft(
            UUID organisationId, UUID examId, UUID snapshotId, UUID actorId, boolean administrator);
    ExamPaperSnapshot publish(UUID organisationId, UUID examId, UUID actorId, UUID correlationId);
    List<Question> searchQuestionBank(UUID organisationId, UUID examId, UUID actorId,
                                      boolean administrator, QuestionBankQuestionProvider.Filter filter,
                                      String accessToken);
    List<ExamPaperItem> autoSelect(UUID organisationId, UUID examId, UUID snapshotId, UUID actorId,
                                   boolean administrator, AutoPaperSelectionCommand command,
                                   String accessToken);

    record PaperItemCommand(
            UUID sectionId, UUID questionVersionId, int sequence,
            QuestionDifficulty difficulty, String questionType, BigDecimal marks, BigDecimal negativeMarks) {
    }

    record AutoPaperSelectionCommand(
            UUID sectionId, int questionCount, QuestionDifficulty difficulty,
            UUID categoryId, String questionType, BigDecimal marks, BigDecimal negativeMarks) {
    }
}
