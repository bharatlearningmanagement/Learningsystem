package com.lms.exam.bean.request.academic;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public final class AssessmentSchemeRequests {
    private AssessmentSchemeRequests() {}

    public record CreateSchemeRequest(
            @NotNull UUID programmeStructureId,
            @NotNull UUID programmeSubjectMappingId,
            @NotNull @DecimalMin("0.01") BigDecimal maximumMarks,
            @NotNull @DecimalMin("0.00") BigDecimal passingMarks,
            @NotNull @DecimalMin("0.00") BigDecimal theoryMarks,
            @NotNull @DecimalMin("0.00") BigDecimal practicalMarks,
            @NotNull @DecimalMin("0.00") BigDecimal internalMarks,
            @NotNull @DecimalMin("0.00") BigDecimal externalMarks,
            LocalDate effectiveFrom,
            LocalDate effectiveTo) {}

    public record ApproveSchemeRequest(@NotNull @Min(0) Long version, String remarks) {}

    public record LinkExamAcademicRequest(
            @NotNull UUID universityId,
            @NotNull UUID departmentId,
            @NotNull UUID academicSessionId,
            @NotNull UUID programmeOfferingId,
            @NotNull UUID programmeStructureId,
            @NotNull UUID semesterId,
            @NotNull UUID programmeSubjectMappingId,
            UUID assessmentSchemeId,
            @Size(max = 40) String paperType,
            @DecimalMin("0.01") BigDecimal maximumMarks) {}
}
