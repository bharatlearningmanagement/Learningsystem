package com.lms.exam.service.proctoring.evidence;

/**
 * Categories of evidence handled by the shared proctoring evidence subsystem.
 * Must stay aligned with the {@code evidence_type} check constraint on
 * {@code proctoring_evidence} (see V18 migration).
 */
public enum EvidenceType {
    ADMIT_CARD,
    ROOM_INSPECTION_VIDEO,
    WEBCAM_SCREENSHOT,
    SCREEN_SHARE_SCREENSHOT,
    EXAM_RECORDING,
    INCIDENT_VIDEO_SEGMENT,
    SUPERVISOR_UPLOAD
}
