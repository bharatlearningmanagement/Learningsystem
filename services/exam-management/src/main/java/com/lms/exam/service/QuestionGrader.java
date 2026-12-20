package com.lms.exam.service;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public interface QuestionGrader {
    List<GradeResult> grade(UUID examId, UUID candidateId, UUID attemptId,
                            List<Answer> answers, String accessToken);

    record Answer(UUID questionVersionId, String answer, BigDecimal marks, BigDecimal negativeMarks) {
    }

    record GradeResult(UUID questionVersionId, BigDecimal awardedMarks) {
    }
}
