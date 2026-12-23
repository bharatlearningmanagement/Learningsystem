package com.lms.exam.service.proctoring.screenshotmanagement;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Captures, uploads, and retrieves authorised screenshot evidence associated with
 * candidates, exam attempts, and incidents. Uses the shared evidence subsystem.
 */
public interface ScreenshotEvidenceService {

    Screenshot upload(
            UUID organisationId,
            UUID examId,
            UUID attemptId,
            UUID sessionId,
            UUID candidateId,
            UUID uploadedBy,
            String source,
            String originalFilename,
            byte[] content,
            String candidateDescription,
            String eventDescription);

    List<Screenshot> listByExam(UUID organisationId, UUID examId, int page, int size);

    List<Screenshot> listByAttempt(UUID organisationId, UUID attemptId, int page, int size);

    record Screenshot(
            UUID id,
            UUID examId,
            UUID examAttemptId,
            UUID sessionId,
            UUID candidateId,
            UUID evidenceId,
            String source,
            String candidateDescription,
            String eventDescription,
            UUID capturedBy,
            Instant capturedAt) {}
}
