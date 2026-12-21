package com.lms.exam.bean.request;

import com.lms.exam.domain.SectionSelectionMode;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.Map;

public record SectionRuleRequest(
        @NotNull SectionSelectionMode selectionMode,
        @Min(0) @Max(100) int targetQuestionCount,
        @NotNull Map<String, String> filterCriteria) {
}
