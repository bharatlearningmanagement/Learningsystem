package com.lms.exam.admission;

import com.lms.exam.admission.exception.AdmissionApiException;
import com.lms.exam.admission.workflow.AdmissionWorkflowEngine;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AdmissionWorkflowEngineTest {

    private final AdmissionWorkflowEngine engine = new AdmissionWorkflowEngine();

    @Test
    void fullHappyPathSteps1Through7() {
        engine.validateTransition(AdmissionWorkflowEngine.DRAFT, AdmissionWorkflowEngine.SUBMITTED_TO_TL);
        engine.validateTransition(AdmissionWorkflowEngine.SUBMITTED_TO_TL, AdmissionWorkflowEngine.FORWARDED_TO_CONSULTANT);
        engine.validateTransition(AdmissionWorkflowEngine.FORWARDED_TO_CONSULTANT, AdmissionWorkflowEngine.FORWARDED_TO_DEPARTMENT);
        engine.validateTransition(AdmissionWorkflowEngine.FORWARDED_TO_DEPARTMENT, AdmissionWorkflowEngine.DEPT_APPROVED_LOCKED_FOR_FEE);
        assertTrue(engine.isTerminal(AdmissionWorkflowEngine.DEPT_APPROVED_LOCKED_FOR_FEE));
        assertEquals(7, engine.stepForStatus(AdmissionWorkflowEngine.DEPT_APPROVED_LOCKED_FOR_FEE));
    }

    @Test
    void correctionAndResubmitLoopWorks() {
        engine.validateTransition(AdmissionWorkflowEngine.SUBMITTED_TO_TL, AdmissionWorkflowEngine.CORRECTION_REQUESTED);
        assertTrue(engine.isEditable(AdmissionWorkflowEngine.CORRECTION_REQUESTED));
        engine.validateTransition(AdmissionWorkflowEngine.CORRECTION_REQUESTED, AdmissionWorkflowEngine.SUBMITTED_TO_TL);
        engine.validateTransition(AdmissionWorkflowEngine.FORWARDED_TO_CONSULTANT, AdmissionWorkflowEngine.CORRECTION_REQUESTED);
        engine.validateTransition(AdmissionWorkflowEngine.CORRECTION_REQUESTED, AdmissionWorkflowEngine.SUBMITTED_TO_TL);
    }

    @Test
    void departmentRejectIsTerminalAndCannotProgressBeyondStep7() {
        engine.validateTransition(AdmissionWorkflowEngine.FORWARDED_TO_DEPARTMENT, AdmissionWorkflowEngine.DEPT_REJECTED);
        assertTrue(engine.isTerminal(AdmissionWorkflowEngine.DEPT_REJECTED));
        assertThrows(AdmissionApiException.class, () ->
                engine.validateTransition(AdmissionWorkflowEngine.DEPT_APPROVED_LOCKED_FOR_FEE, AdmissionWorkflowEngine.DRAFT));
        assertThrows(AdmissionApiException.class, () ->
                engine.validateTransition(AdmissionWorkflowEngine.DEPT_REJECTED, AdmissionWorkflowEngine.SUBMITTED_TO_TL));
    }

    @Test
    void skippingVerificationStepsIsBlocked() {
        assertThrows(AdmissionApiException.class, () ->
                engine.validateTransition(AdmissionWorkflowEngine.DRAFT, AdmissionWorkflowEngine.DEPT_APPROVED_LOCKED_FOR_FEE));
        assertThrows(AdmissionApiException.class, () ->
                engine.validateTransition(AdmissionWorkflowEngine.SUBMITTED_TO_TL, AdmissionWorkflowEngine.FORWARDED_TO_DEPARTMENT));
        assertThrows(AdmissionApiException.class, () ->
                engine.validateTransition(AdmissionWorkflowEngine.SUBMITTED_TO_TL, AdmissionWorkflowEngine.DEPT_APPROVED_LOCKED_FOR_FEE));
    }
}
