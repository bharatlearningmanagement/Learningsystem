package com.lms.exam.service.proctoring.incidentmanagement;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Extended incident management supporting manual reports, evidence association,
 * policy-backed human review decisions, escalation, confirmed policy violations,
 * and candidate appeals.
 */
public interface IncidentManagementService {

    IncidentService.Incident createManualIncident(
            UUID organisationId,
            UUID attemptId,
            UUID reporterId,
            String incidentType,
            String description);

    IncidentEvidence linkEvidence(
            UUID organisationId,
            UUID incidentId,
            UUID evidenceId,
            UUID recordingId,
            Integer segmentStartMs,
            Integer segmentEndMs,
            String caption,
            UUID actorId);

    List<IncidentEvidence> listEvidence(UUID organisationId, UUID incidentId);

    ReviewDecision recordDecision(
            UUID organisationId,
            UUID examId,
            UUID incidentId,
            UUID reviewerId,
            long version,
            String decision,
            String policyReference,
            String evidenceSummary,
            String rationale);

    List<ReviewDecision> listDecisions(UUID organisationId, UUID examId, UUID incidentId);

    Appeal submitAppeal(UUID organisationId, UUID incidentId, UUID candidateId, String statement);

    List<Appeal> listAppeals(UUID organisationId, UUID incidentId);

    record IncidentEvidence(
            UUID id,
            UUID incidentId,
            UUID evidenceId,
            UUID recordingId,
            Integer segmentStartMs,
            Integer segmentEndMs,
            String caption,
            UUID linkedBy,
            Instant linkedAt) {}

    record ReviewDecision(
            UUID id,
            UUID incidentId,
            UUID reviewerId,
            String decision,
            String policyReference,
            String evidenceSummary,
            String rationale,
            Instant decidedAt) {}

    record Appeal(
            UUID id,
            UUID incidentId,
            UUID candidateId,
            String statement,
            String status,
            UUID decidedBy,
            String decisionNotes,
            Instant submittedAt,
            Instant decidedAt) {}
}
