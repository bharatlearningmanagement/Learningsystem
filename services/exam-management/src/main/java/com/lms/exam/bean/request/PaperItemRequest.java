package com.lms.exam.bean.request;

import com.lms.exam.domain.QuestionDifficulty;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record PaperItemRequest(
        @NotNull UUID sectionId,
        @NotNull UUID questionVersionId,
        @Positive int sequence,
        QuestionDifficulty difficulty,
        @Size(max = 30) String questionType,
        @NotNull @DecimalMin(value = "0.01") BigDecimal marks,
        @DecimalMin(value = "0.00") BigDecimal negativeMarks) {
}
