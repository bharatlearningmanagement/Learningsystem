package com.lms.exam.service.proctoring.common;

/**
 * Shared pre-examination verification lifecycle status.
 */
public enum PreExamStatus {
    NOT_STARTED,
    IN_PROGRESS,
    PENDING_REVIEW,
    VERIFIED,
    FAILED,
    EXPIRED
}
