package com.lms.exam.bean.request.academic;

import com.lms.exam.domain.academic.AcademicStatus;
import com.lms.exam.domain.academic.SubjectType;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

public final class SubjectRequests {
    private SubjectRequests() {}

    public record CreateSubjectRequest(
            @NotNull UUID universityId,
            @NotBlank @Size(max = 50) String subjectCode,
            @NotBlank @Size(max = 200) String subjectName,
            @Size(max = 2000) String description,
            @NotNull SubjectType subjectType,
            @NotNull @DecimalMin("0.00") BigDecimal defaultCredits) {}

    public record UpdateSubjectRequest(
            @NotNull @Min(0) Long version,
            @NotBlank @Size(max = 50) String subjectCode,
            @NotBlank @Size(max = 200) String subjectName,
            @Size(max = 2000) String description,
            @NotNull SubjectType subjectType,
            @NotNull @DecimalMin("0.00") BigDecimal defaultCredits) {}

    public record CreateMappingRequest(
            @NotNull UUID programmeStructureId,
            @NotNull UUID semesterId,
            @NotNull UUID subjectId,
            @Size(max = 50) String subjectCodeOverride,
            @DecimalMin("0.00") BigDecimal credits,
            boolean isMandatory,
            LocalDate effectiveFrom,
            LocalDate effectiveTo) {}

    public record UpdateMappingRequest(
            @NotNull @Min(0) Long version,
            @Size(max = 50) String subjectCodeOverride,
            @NotNull @DecimalMin("0.00") BigDecimal credits,
            boolean isMandatory,
            LocalDate effectiveFrom,
            LocalDate effectiveTo) {}

    public record StatusRequest(@NotNull @Min(0) Long version, @NotNull AcademicStatus status) {}
}
