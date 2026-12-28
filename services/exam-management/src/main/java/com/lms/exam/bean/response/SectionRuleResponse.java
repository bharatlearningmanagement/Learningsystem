package com.lms.exam.bean.response;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

public record SectionRuleResponse(
        UUID ruleId,
        UUID sectionId,
        String selectionMode,
        int targetQuestionCount,
        Map<String, String> filterCriteria,
        Instant updatedAt) {
}
