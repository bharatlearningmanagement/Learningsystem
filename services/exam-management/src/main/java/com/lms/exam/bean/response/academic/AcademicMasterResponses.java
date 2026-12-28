package com.lms.exam.bean.response.academic;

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
            String status,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record ProgrammeTypeResponse(
            UUID id,
            String code,
            String name,
            String description,
            boolean isIntegrated,
            String status,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record DegreeResponse(
            UUID id,
            String code,
            String name,
            String degreeLevel,
            String description,
            String status,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record ProgrammeResponse(
            UUID id,
            UUID degreeId,
            String degreeCode,
            String degreeName,
            String degreeLevel,
            UUID programmeTypeId,
            String programmeTypeCode,
            String programmeTypeName,
            boolean isIntegrated,
            String code,
            String name,
            String description,
            String status,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record SpecialisationResponse(
            UUID id,
            String code,
            String name,
            String description,
            String status,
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
            String status,
            Instant createdAt,
            Instant updatedAt,
            long version) {}
}
