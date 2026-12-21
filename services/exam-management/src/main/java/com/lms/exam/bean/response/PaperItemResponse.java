package com.lms.exam.bean.response;

import com.lms.exam.domain.QuestionDifficulty;

import java.math.BigDecimal;
import java.util.UUID;

public record PaperItemResponse(
        UUID id,
        UUID sectionId,
        UUID questionVersionId,
        int sequence,
        QuestionDifficulty difficulty,
        String questionType,
        BigDecimal marks,
        BigDecimal negativeMarks) {
}
