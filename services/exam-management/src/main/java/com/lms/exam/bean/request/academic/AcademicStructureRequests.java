package com.lms.exam.bean.request.academic;

import com.lms.exam.domain.academic.AcademicPattern;
import com.lms.exam.domain.academic.AcademicStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

public final class AcademicStructureRequests {
    private AcademicStructureRequests() {}

    public record CreateStructureRequest(
            @NotNull UUID programmeOfferingId,
            @Min(1) @Max(12) int totalDurationYears,
            @Min(1) @Max(30) int totalSemesters,
            @NotNull AcademicPattern academicPattern,
            LocalDate effectiveFrom,
            LocalDate effectiveTo,
            boolean autoGenerateTerms) {}

    public record UpdateStructureStatusRequest(
            @NotNull @Min(0) Long version,
            @NotNull AcademicStatus status) {}

    public record CreatePhaseRequest(
            @Min(1) int sequenceNo,
            @NotBlank @Size(max = 150) String phaseName,
            UUID qualificationId,
            @Min(1) @Max(12) int startYear,
            @Min(1) @Max(12) int endYear,
            @Min(1) @Max(30) int startSemester,
            @Min(1) @Max(30) int endSemester,
            boolean exitQualificationAllowed) {}

    public record CreateSessionRequest(
            @NotNull UUID universityId,
            @NotBlank @Size(max = 30) String sessionCode,
            @NotBlank @Size(max = 150) String sessionName,
            @NotNull LocalDate startDate,
            @NotNull LocalDate endDate,
            boolean isCurrent) {}

    public record GenerateSessionsRequest(
            @NotNull UUID universityId,
            @Min(1900) @Max(2200) int startYear,
            @Min(1) @Max(12) Integer startMonth,
            @Min(1) @Max(28) Integer startDay,
            @Min(1) @Max(10) Integer count) {}

    public record SessionVersionRequest(@NotNull @Min(0) Long version) {}
}
