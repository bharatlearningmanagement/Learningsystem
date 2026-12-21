package com.lms.exam.bean.response;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import tools.jackson.databind.JsonNode;

public record AdminAttemptReviewResponse(AdminAttemptResponse attempt, List<Question> questions) {
    public record Question(
            UUID sectionId, String sectionName, UUID questionVersionId, int sequence, BigDecimal marks,
            String questionType, JsonNode content, JsonNode options, String answer) {
    }
}
