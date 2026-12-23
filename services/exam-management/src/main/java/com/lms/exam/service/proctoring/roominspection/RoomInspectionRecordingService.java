package com.lms.exam.service.proctoring.roominspection;

import java.util.List;
import java.util.UUID;

/**
 * Uploads and attaches room inspection video recordings via the shared evidence subsystem.
 */
public interface RoomInspectionRecordingService {

    RoomInspectionService.RoomInspection uploadRecording(
            UUID organisationId,
            UUID examId,
            UUID candidateId,
            String originalFilename,
            byte[] content,
            List<String> completedSteps,
            String candidateNotes);
}
