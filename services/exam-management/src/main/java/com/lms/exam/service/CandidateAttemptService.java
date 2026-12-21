package com.lms.exam.service;

import com.lms.exam.bean.response.CandidateAttemptResponse;
import com.lms.exam.bean.response.ProctorEventResponse;
import com.lms.exam.domain.ProctorEventType;
import tools.jackson.databind.JsonNode;
import java.time.Instant;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

public interface CandidateAttemptService {
    CandidateAttemptResponse start(UUID candidateId, UUID examId, String accessToken);
    CandidateAttemptResponse saveAnswer(
            UUID candidateId, UUID attemptId, UUID questionVersionId, String answer);
    CandidateAttemptResponse submit(UUID candidateId, UUID attemptId, String accessToken);
    CandidateAttemptResponse navigate(UUID candidateId, UUID attemptId, UUID questionVersionId);
    CandidateAttemptResponse markForReview(
            UUID candidateId, UUID attemptId, UUID questionVersionId, boolean marked);
    boolean finalizeExpired(UUID attemptId);
    boolean gradePending(UUID attemptId, String serviceToken);
    CandidateAttemptResponse get(UUID candidateId, UUID attemptId);
    Page<CandidateAttemptResponse> list(UUID candidateId, Pageable pageable);
    ProctorEventResponse recordProctorEvent(
            UUID candidateId, UUID attemptId, ProctorEventType eventType, Instant occurredAt, JsonNode metadata);
    Page<ProctorEventResponse> reviewProctorEvents(UUID organisationId, UUID examId, Pageable pageable);
}
