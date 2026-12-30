package com.lms.exam.lms;

import com.lms.exam.lms.exception.LmsApiException;
import com.lms.exam.lms.workflow.LmsApprovalEngine;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class LmsApprovalEngineTest {
    private final LmsApprovalEngine engine = new LmsApprovalEngine();

    @Test
    void validSlmLifecycleTransitionsAllowed() {
        assertDoesNotThrow(() -> engine.validateTransition("DRAFT", "SUBMITTED"));
        assertDoesNotThrow(() -> engine.validateTransition("SUBMITTED", "UNDER_REVIEW"));
        assertDoesNotThrow(() -> engine.validateTransition("UNDER_REVIEW", "APPROVED"));
        assertDoesNotThrow(() -> engine.validateTransition("RETURNED_FOR_CORRECTION", "SUBMITTED"));
        assertDoesNotThrow(() -> engine.validateTransition("REJECTED", "SUBMITTED"));
    }

    @Test
    void invalidTransitionsRejected() {
        assertThrows(LmsApiException.class, () -> engine.validateTransition("DRAFT", "APPROVED"));
        assertThrows(LmsApiException.class, () -> engine.validateTransition("APPROVED", "SUBMITTED"));
        assertThrows(LmsApiException.class, () -> engine.validateTransition("APPROVED", "REJECTED"));
    }

    @Test
    void creatorAndSubmitterCannotSelfApprove() {
        UUID creator = UUID.randomUUID();
        UUID submitter = UUID.randomUUID();
        UUID approver = UUID.randomUUID();
        assertThrows(LmsApiException.class, () -> engine.enforceSegregationOfDuties(creator, submitter, creator, "APPROVED"));
        assertThrows(LmsApiException.class, () -> engine.enforceSegregationOfDuties(creator, submitter, submitter, "APPROVED"));
        assertDoesNotThrow(() -> engine.enforceSegregationOfDuties(creator, submitter, approver, "APPROVED"));
    }

    @Test
    void normalizesReviewActions() {
        assertEquals("APPROVED", engine.normalizeAction("approve"));
        assertEquals("UNDER_REVIEW", engine.normalizeAction("start_review"));
        assertEquals("RETURNED_FOR_CORRECTION", engine.normalizeAction("return"));
        assertThrows(LmsApiException.class, () -> engine.normalizeAction("DELETE"));
    }
}
