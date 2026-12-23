package com.lms.exam.bean.request.academic;

import com.lms.exam.domain.academic.AcademicStatus;
import com.lms.exam.domain.academic.DegreeLevel;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

public final class AcademicMasterRequests {
    private AcademicMasterRequests() {}

    public record StatusRequest(@NotNull @Min(0) Long version, @NotNull AcademicStatus status) {}

    public record CreateDepartmentRequest(
            @NotNull UUID universityId,
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 2000) String description,
            UUID externalDepartmentId) {}

    public record UpdateDepartmentRequest(
            @NotNull @Min(0) Long version,
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 2000) String description,
            UUID externalDepartmentId) {}

    public record CreateProgrammeTypeRequest(
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 150) String name,
            @Size(max = 2000) String description,
            boolean isIntegrated) {}

    public record UpdateProgrammeTypeRequest(
            @NotNull @Min(0) Long version,
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 150) String name,
            @Size(max = 2000) String description,
            boolean isIntegrated) {}

    public record CreateDegreeRequest(
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 200) String name,
            @NotNull DegreeLevel degreeLevel,
            @Size(max = 2000) String description) {}

    public record UpdateDegreeRequest(
            @NotNull @Min(0) Long version,
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 200) String name,
            @NotNull DegreeLevel degreeLevel,
            @Size(max = 2000) String description) {}

    public record CreateProgrammeRequest(
            @NotNull UUID degreeId,
            @NotNull UUID programmeTypeId,
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 2000) String description) {}

    public record UpdateProgrammeRequest(
            @NotNull @Min(0) Long version,
            @NotNull UUID degreeId,
            @NotNull UUID programmeTypeId,
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 2000) String description) {}

    public record CreateSpecialisationRequest(
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 2000) String description) {}

    public record UpdateSpecialisationRequest(
            @NotNull @Min(0) Long version,
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 2000) String description) {}

    public record CreateOfferingRequest(
            @NotNull UUID universityId,
            @NotNull UUID departmentId,
            @NotNull UUID programmeId,
            UUID specialisationId,
            LocalDate effectiveFrom,
            LocalDate effectiveTo) {}

    public record UpdateOfferingRequest(
            @NotNull @Min(0) Long version,
            LocalDate effectiveFrom,
            LocalDate effectiveTo) {}
}
