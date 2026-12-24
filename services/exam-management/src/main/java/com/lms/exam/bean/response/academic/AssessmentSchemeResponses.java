package com.lms.exam.bean.response.academic;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class AssessmentSchemeResponses {
    private AssessmentSchemeResponses() {}

    public record SchemeResponse(
            UUID id,
            UUID programmeStructureId,
            UUID programmeSubjectMappingId,
            String effectiveSubjectCode,
            String subjectName,
            int schemeVersion,
            BigDecimal maximumMarks,
            BigDecimal passingMarks,
            BigDecimal theoryMarks,
            BigDecimal practicalMarks,
            BigDecimal internalMarks,
            BigDecimal externalMarks,
            LocalDate effectiveFrom,
            LocalDate effectiveTo,
            String status,
            UUID createdBy,
            UUID approvedBy,
            String approvalComment,
            Instant approvedAt,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record ExamAcademicLinkResponse(
            UUID examId,
            String examCode,
            UUID universityId,
            UUID departmentId,
            UUID academicSessionId,
            UUID programmeOfferingId,
            UUID programmeStructureId,
            UUID semesterId,
            UUID programmeSubjectMappingId,
            UUID assessmentSchemeId,
            String paperType,
            BigDecimal maximumMarks) {}

    public record GeneratedExamCodeResponse(String examCode) {}
}
