package com.lms.exam.bean.response;

import tools.jackson.databind.JsonNode;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

public record CandidatePaperResponse(UUID examId, UUID snapshotId, int version, List<Section> sections) {
    public record Section(
            UUID sectionId,
            String name,
            String description,
            int sequence,
            Integer durationMinutes,
            boolean negativeMarking,
            List<Question> questions) {
    }

    public record Question(
            UUID questionVersionId,
            int sequence,
            String questionType,
            JsonNode content,
            JsonNode options,
            BigDecimal marks,
            BigDecimal negativeMarks) {
    }
}
