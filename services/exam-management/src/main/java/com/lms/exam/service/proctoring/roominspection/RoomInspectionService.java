package com.lms.exam.service.proctoring.roominspection;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Coordinates guided 360-degree room inspection instructions and candidate workflow.
 * Standard webcams cannot capture an entire room in a single view; candidates are
 * guided through repositioning steps and reviewers must not assume guaranteed coverage.
 */
public interface RoomInspectionService {

    List<String> GUIDED_STEPS = List.of(
            "SHOW_DESK_SURFACE",
            "PAN_LEFT_WALL",
            "PAN_BACK_WALL",
            "PAN_RIGHT_WALL",
            "SHOW_CEILING_AND_FLOOR_AREA",
            "CONFIRM_NO_UNAUTHORISED_MATERIALS");

    RoomInspection start(UUID organisationId, UUID examId, UUID candidateId);

    List<RoomInspection> findOwn(UUID organisationId, UUID examId, UUID candidateId);

    record RoomInspection(
            UUID id,
            UUID organisationId,
            UUID examId,
            UUID candidateId,
            UUID evidenceId,
            String status,
            List<String> guidanceStepsCompleted,
            String candidateNotes,
            UUID reviewedBy,
            Instant reviewedAt,
            String reviewNotes,
            Instant createdAt,
            Instant updatedAt,
            long version) {}
}
