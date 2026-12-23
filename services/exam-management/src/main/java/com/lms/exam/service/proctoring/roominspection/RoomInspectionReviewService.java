package com.lms.exam.service.proctoring.roominspection;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Allows authorised proctors and administrators to review room inspections,
 * approve/reject submissions, or request reinspection with full audit history.
 */
public interface RoomInspectionReviewService {

    List<RoomInspectionService.RoomInspection> list(UUID organisationId, UUID examId, int page, int size);

    List<HistoryEntry> history(UUID organisationId, UUID examId, UUID inspectionId, int page, int size);

    RoomInspectionService.RoomInspection review(
            UUID organisationId,
            UUID examId,
            UUID inspectionId,
            UUID reviewerId,
            long version,
            String decision,
            String notes);

    record HistoryEntry(
            UUID id,
            UUID actorId,
            String action,
            String previousStatus,
            String newStatus,
            String notes,
            Instant occurredAt) {}
}
