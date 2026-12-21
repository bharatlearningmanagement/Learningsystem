package com.lms.exam.bean.request;

import com.lms.exam.domain.QuestionDifficulty;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record AutoPaperSelectionRequest(
        @NotNull UUID sectionId,
        @Positive @Max(100) int questionCount,
        QuestionDifficulty difficulty,
        UUID questionCategoryId,
        @Size(max = 30) String questionType,
        @NotNull @DecimalMin("0.01") BigDecimal marks,
        @DecimalMin("0.00") BigDecimal negativeMarks) {
}
