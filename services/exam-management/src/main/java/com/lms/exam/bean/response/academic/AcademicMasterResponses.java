package com.lms.exam.bean.response.academic;

import com.lms.exam.domain.academic.AcademicStatus;
import com.lms.exam.domain.academic.DegreeLevel;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class AcademicMasterResponses {
    private AcademicMasterResponses() {}

    public record DepartmentResponse(
            UUID id,
            UUID universityId,
            String universityName,
            String code,
            String name,
            String description,
            UUID externalDepartmentId,
            AcademicStatus status,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record ProgrammeTypeResponse(
            UUID id,
            String code,
            String name,
            String description,
            boolean isIntegrated,
            AcademicStatus status,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record DegreeResponse(
            UUID id,
            String code,
            String name,
            DegreeLevel degreeLevel,
            String description,
            AcademicStatus status,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record ProgrammeResponse(
            UUID id,
            UUID degreeId,
            String degreeCode,
            String degreeName,
            DegreeLevel degreeLevel,
            UUID programmeTypeId,
            String programmeTypeCode,
            String programmeTypeName,
            boolean isIntegrated,
            String code,
            String name,
            String description,
            AcademicStatus status,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record SpecialisationResponse(
            UUID id,
            String code,
            String name,
            String description,
            AcademicStatus status,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record OfferingResponse(
            UUID id,
            UUID universityId,
            String universityCode,
            String universityName,
            UUID departmentId,
            String departmentCode,
            String departmentName,
            UUID degreeId,
            String degreeCode,
            String degreeName,
            UUID programmeId,
            String programmeCode,
            String programmeName,
            UUID programmeTypeId,
            String programmeTypeName,
            boolean isIntegrated,
            UUID specialisationId,
            String specialisationCode,
            String specialisationName,
            LocalDate effectiveFrom,
            LocalDate effectiveTo,
            AcademicStatus status,
            Instant createdAt,
            Instant updatedAt,
            long version) {}
}
