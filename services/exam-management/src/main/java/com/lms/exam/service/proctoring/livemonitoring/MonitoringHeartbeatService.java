package com.lms.exam.service.proctoring.livemonitoring;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface MonitoringHeartbeatService {
    record Session(UUID id, UUID attemptId, UUID candidateId, Instant lastHeartbeatAt, String connectionStatus) {}
    record Interruption(UUID id, Instant lastHeartbeatAt, Instant reconnectedAt) {}

    Session heartbeat(UUID organisationId, UUID candidateId, UUID attemptId);
    List<Session> list(UUID organisationId, UUID examId, int page, int size);
    List<Interruption> interruptions(UUID organisationId, UUID examId, UUID sessionId, int page, int size);
}
