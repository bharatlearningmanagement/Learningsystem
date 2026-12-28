package com.lms.exam.bean.request;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.UUID;

public record CreateExamRequest(
        @NotBlank @Size(max = 50) String code,
        @NotBlank @Size(max = 255) String name,
        String description,
        @NotNull UUID categoryId,
        @NotNull String type,
        @NotNull String mode,
        @Positive int durationMinutes,
        @NotNull @DecimalMin("0.00") BigDecimal passingMarks,
        @DecimalMin("0.00") @DecimalMax("100.00") BigDecimal passingPercentage,
        @Size(max = 100000) String instructions) {
}
