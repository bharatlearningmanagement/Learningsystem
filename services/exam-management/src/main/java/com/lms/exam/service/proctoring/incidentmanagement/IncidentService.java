package com.lms.exam.service.proctoring.incidentmanagement;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface IncidentService {
    record Incident(UUID id, UUID examId, UUID attemptId, UUID candidateId, String incidentType,
                    String description, String status, Instant createdAt, Instant updatedAt, long version) {}
    record History(UUID id, UUID actorId, String action, String previousStatus, String newStatus,
                   String notes, Instant occurredAt) {}

    Incident report(UUID organisationId, UUID candidateId, UUID attemptId, String description);
    List<Incident> list(UUID organisationId, UUID examId, int page, int size);
    List<History> history(UUID organisationId, UUID examId, UUID incidentId, int page, int size);
    Incident review(UUID organisationId, UUID examId, UUID incidentId, UUID actorId,
                    long version, String status, String notes);
}
