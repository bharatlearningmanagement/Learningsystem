package com.lms.exam.service;

import tools.jackson.databind.JsonNode;

import java.util.UUID;

public interface CandidateQuestionContentProvider {
    CandidateQuestion fetch(UUID organisationId, UUID questionVersionId, String accessToken);

    record CandidateQuestion(UUID questionVersionId, String questionType, JsonNode content, JsonNode options) {
    }
}
