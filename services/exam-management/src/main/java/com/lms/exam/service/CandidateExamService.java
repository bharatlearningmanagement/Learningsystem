package com.lms.exam.service;

import com.lms.exam.bean.response.CandidateExamResponse;
import com.lms.exam.bean.response.CandidatePaperResponse;

import java.util.List;
import java.util.UUID;

public interface CandidateExamService {
    List<CandidateExamResponse> listAssignedExams(UUID candidateId);
    CandidatePaperResponse getAssignedPaper(UUID candidateId, UUID examId, String accessToken);
}
