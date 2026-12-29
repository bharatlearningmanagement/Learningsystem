package com.lms.exam.admission.workflow;

import com.lms.exam.admission.exception.AdmissionApiException;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

/**
 * Independent Admission Workflow Engine implementing PDF Steps 1 through 7 inclusive
 * (IIMT_CDOE_Module_Structure.pdf).
 *
 * Strictly stops at Step 7 (Department Verification):
 * - Approval assigns Enrollment No. and locks record for fee payment (DEPT_APPROVED_LOCKED_FOR_FEE).
 * - Rejection ends at DEPT_REJECTED.
 * Steps 8-12 (Fee Payment, Wallet Deduction, Enrolment, LMS Access) are NOT part of this engine.
 */
@Component
public class AdmissionWorkflowEngine {

    public static final String DRAFT = "DRAFT";
    public static final String SUBMITTED_TO_TL = "SUBMITTED_TO_TL";
    public static final String CORRECTION_REQUESTED = "CORRECTION_REQUESTED";
    public static final String FORWARDED_TO_CONSULTANT = "FORWARDED_TO_CONSULTANT";
    public static final String FORWARDED_TO_DEPARTMENT = "FORWARDED_TO_DEPARTMENT";
    public static final String DEPT_APPROVED_LOCKED_FOR_FEE = "DEPT_APPROVED_LOCKED_FOR_FEE";
    public static final String DEPT_REJECTED = "DEPT_REJECTED";

    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = Map.of(
            DRAFT, Set.of(SUBMITTED_TO_TL),
            CORRECTION_REQUESTED, Set.of(SUBMITTED_TO_TL),
            SUBMITTED_TO_TL, Set.of(FORWARDED_TO_CONSULTANT, CORRECTION_REQUESTED),
            FORWARDED_TO_CONSULTANT, Set.of(FORWARDED_TO_DEPARTMENT, CORRECTION_REQUESTED),
            FORWARDED_TO_DEPARTMENT, Set.of(DEPT_APPROVED_LOCKED_FOR_FEE, DEPT_REJECTED)
    );

    private static final Map<String, Integer> STEP_FOR_STATUS = Map.of(
            DRAFT, 2,
            CORRECTION_REQUESTED, 2,
            SUBMITTED_TO_TL, 5,
            FORWARDED_TO_CONSULTANT, 6,
            FORWARDED_TO_DEPARTMENT, 7,
            DEPT_APPROVED_LOCKED_FOR_FEE, 7,
            DEPT_REJECTED, 7
    );

    public void validateTransition(String currentStatus, String targetStatus) {
        if (!ALLOWED_TRANSITIONS.getOrDefault(currentStatus, Set.of()).contains(targetStatus)) {
            throw AdmissionApiException.conflict(
                    "Invalid admission workflow transition: " + currentStatus + " -> " + targetStatus);
        }
    }

    public int stepForStatus(String status) {
        return STEP_FOR_STATUS.getOrDefault(status, 1);
    }

    public boolean isEditable(String status) {
        return DRAFT.equals(status) || CORRECTION_REQUESTED.equals(status);
    }

    public boolean isTerminal(String status) {
        return DEPT_APPROVED_LOCKED_FOR_FEE.equals(status) || DEPT_REJECTED.equals(status);
    }
}
