package com.lms.exam.lms.workflow;

import com.lms.exam.lms.exception.LmsApiException;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Enforces the approved SLM lifecycle state machine and segregation of duties.
 * States: DRAFT -> SUBMITTED -> UNDER_REVIEW -> APPROVED | REJECTED | RETURNED_FOR_CORRECTION
 */
@Component
public class LmsApprovalEngine {

    public static final String DRAFT = "DRAFT";
    public static final String SUBMITTED = "SUBMITTED";
    public static final String UNDER_REVIEW = "UNDER_REVIEW";
    public static final String APPROVED = "APPROVED";
    public static final String REJECTED = "REJECTED";
    public static final String RETURNED_FOR_CORRECTION = "RETURNED_FOR_CORRECTION";

    private static final Map<String, Set<String>> ALLOWED_TRANSITIONS = Map.of(
            DRAFT, Set.of(SUBMITTED),
            RETURNED_FOR_CORRECTION, Set.of(SUBMITTED),
            REJECTED, Set.of(SUBMITTED),
            SUBMITTED, Set.of(UNDER_REVIEW, APPROVED, REJECTED, RETURNED_FOR_CORRECTION),
            UNDER_REVIEW, Set.of(APPROVED, REJECTED, RETURNED_FOR_CORRECTION),
            APPROVED, Set.of()
    );

    public void validateTransition(String fromStatus, String toStatus) {
        Set<String> allowed = ALLOWED_TRANSITIONS.getOrDefault(fromStatus, Set.of());
        if (!allowed.contains(toStatus)) {
            throw LmsApiException.conflict("Invalid SLM approval transition from " + fromStatus + " to " + toStatus);
        }
    }

    public void enforceSegregationOfDuties(UUID createdBy, UUID submittedBy, UUID approverId, String targetStatus) {
        if (APPROVED.equals(targetStatus) || UNDER_REVIEW.equals(targetStatus)
                || REJECTED.equals(targetStatus) || RETURNED_FOR_CORRECTION.equals(targetStatus)) {
            if (approverId.equals(createdBy)) {
                throw LmsApiException.forbidden("Creator cannot review or approve their own Self-Learning Material");
            }
            if (submittedBy != null && approverId.equals(submittedBy)) {
                throw LmsApiException.forbidden("Submitter cannot review or approve their own submission");
            }
        }
    }

    public String normalizeAction(String rawAction) {
        if (rawAction == null || rawAction.isBlank()) {
            throw LmsApiException.badRequest("Review action is required");
        }
        return switch (rawAction.trim().toUpperCase()) {
            case "START_REVIEW", "UNDER_REVIEW" -> UNDER_REVIEW;
            case "APPROVE", "APPROVED" -> APPROVED;
            case "REJECT", "REJECTED" -> REJECTED;
            case "RETURN", "RETURN_FOR_CORRECTION", "RETURNED_FOR_CORRECTION" -> RETURNED_FOR_CORRECTION;
            default -> throw LmsApiException.badRequest(
                    "Unsupported review action '" + rawAction + "'. Allowed: START_REVIEW, APPROVE, REJECT, RETURN_FOR_CORRECTION");
        };
    }
}
