package com.lms.exam.service;

import java.util.UUID;

public interface CandidateEligibilityVerifier {
    boolean isEligible(UUID candidateId, String accessToken);
}
