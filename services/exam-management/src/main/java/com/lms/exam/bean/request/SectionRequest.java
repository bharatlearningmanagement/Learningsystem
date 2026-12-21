package com.lms.exam.bean.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

public record SectionRequest(
        @NotBlank @Size(max = 255) String name,
        String description,
        @Positive int sequence,
        @Positive Integer durationMinutes,
        boolean negativeMarking) {
}
