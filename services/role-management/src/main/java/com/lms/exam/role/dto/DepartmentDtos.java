package com.lms.exam.role.dto;

import com.lms.exam.role.domain.AcademicStatus;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.UUID;

public final class DepartmentDtos {
    private DepartmentDtos() {
    }

    public record StatusRequest(
            @NotNull @Min(0) Long version,
            @NotNull AcademicStatus status
    ) {
    }

    public record CreateDepartmentRequest(
            @NotNull UUID universityId,
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 50) String shortName,
            @Size(max = 30) String departmentType,
            UUID parentDepartmentId,
            UUID headOfDepartmentUserId,
            @Email @Size(max = 150) String contactEmail,
            @Size(max = 30) String contactPhone,
            @Size(max = 150) String buildingLocation,
            Integer establishedYear,
            Integer displayOrder,
            @Size(max = 2000) String description,
            UUID externalDepartmentId
    ) {
    }

    public record UpdateDepartmentRequest(
            @NotNull @Min(0) Long version,
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 50) String shortName,
            @Size(max = 30) String departmentType,
            UUID parentDepartmentId,
            UUID headOfDepartmentUserId,
            @Email @Size(max = 150) String contactEmail,
            @Size(max = 30) String contactPhone,
            @Size(max = 150) String buildingLocation,
            Integer establishedYear,
            Integer displayOrder,
            @Size(max = 2000) String description,
            UUID externalDepartmentId
    ) {
    }

    public record DepartmentResponse(
            UUID id,
            UUID universityId,
            String universityName,
            String code,
            String name,
            String shortName,
            String departmentType,
            UUID parentDepartmentId,
            UUID headOfDepartmentUserId,
            String contactEmail,
            String contactPhone,
            String buildingLocation,
            Integer establishedYear,
            int displayOrder,
            String description,
            UUID externalDepartmentId,
            AcademicStatus status,
            Instant createdAt,
            Instant updatedAt,
            long version
    ) {
    }
}
