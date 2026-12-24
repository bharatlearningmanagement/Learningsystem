package com.lms.exam.service.academic;

import com.lms.exam.bean.request.academic.AssessmentSchemeRequests.CreateSchemeRequest;
import com.lms.exam.bean.request.academic.AssessmentSchemeRequests.LinkExamAcademicRequest;
import com.lms.exam.bean.response.academic.AssessmentSchemeResponses.ExamAcademicLinkResponse;
import com.lms.exam.bean.response.academic.AssessmentSchemeResponses.SchemeResponse;
import org.springframework.data.domain.Page;

import java.util.UUID;

public interface AssessmentSchemeService {
    SchemeResponse create(UUID orgId, UUID actorId, CreateSchemeRequest req);
    SchemeResponse approve(UUID orgId, UUID schemeId, UUID actorId, long version);
    default SchemeResponse approve(UUID orgId, UUID schemeId, UUID actorId, long version, String remarks) {
        return approve(orgId, schemeId, actorId, version);
    }
    SchemeResponse get(UUID orgId, UUID schemeId);
    Page<SchemeResponse> list(UUID orgId, UUID programmeStructureId, UUID programmeSubjectMappingId,
                              String status, int page, int size);
    ExamAcademicLinkResponse linkExam(UUID orgId, UUID examId, UUID actorId, LinkExamAcademicRequest req);
    ExamAcademicLinkResponse getExamLink(UUID orgId, UUID examId);
    String generateExamCode(UUID orgId, UUID academicSessionId, UUID programmeSubjectMappingId);
}
