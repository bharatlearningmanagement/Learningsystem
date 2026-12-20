package com.lms.exam.service;

import com.lms.exam.api.response.CandidateExamResponse;

import java.util.List;
import java.util.UUID;

public interface CandidateExamService {
    List<CandidateExamResponse> listAssignedExams(UUID candidateId);
}
