package com.lms.exam.service.proctoring.activitydetection;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Configurable activity detection service producing structured, observable events
 * for human review. Never automatically classifies events as cheating, never infers
 * intent, and never disqualifies candidates.
 */
public interface ActivityDetectionService {

    enum ObservableEventType {
        MULTIPLE_PERSONS_VISIBLE,
        CANDIDATE_OUT_OF_FRAME,
        CAMERA_OBSTRUCTED,
        CAMERA_DISCONNECTED,
        POSSIBLE_PHONE_VISIBLE,
        TAB_HIDDEN,
        FULLSCREEN_EXITED,
        MONITORING_INTERRUPTED
    }

    DetectionResult recordObservation(
            UUID organisationId,
            UUID sessionId,
            UUID attemptId,
            ObservableEventType eventType,
            String providerName,
            BigDecimal confidence,
            BigDecimal thresholdApplied,
            Map<String, Object> metadata);

    List<DetectionResult> listByAttempt(UUID organisationId, UUID attemptId, int page, int size);

    record DetectionResult(
            UUID id,
            UUID sessionId,
            UUID attemptId,
            ObservableEventType eventType,
            String providerName,
            BigDecimal confidence,
            BigDecimal thresholdApplied,
            boolean forwardedToIncident,
            UUID incidentId,
            String metadataJson,
            Instant detectedAt) {}
}
