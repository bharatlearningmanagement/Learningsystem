package com.lms.exam.bean.response.academic;

import com.lms.exam.domain.academic.AcademicPattern;
import com.lms.exam.domain.academic.AcademicStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class AcademicStructureResponses {
    private AcademicStructureResponses() {}

    public record StructureResponse(
            UUID id,
            UUID programmeOfferingId,
            UUID universityId,
            String universityName,
            UUID departmentId,
            String departmentName,
            UUID degreeId,
            String degreeName,
            UUID programmeId,
            String programmeName,
            UUID specialisationId,
            String specialisationName,
            int structureVersion,
            int totalDurationYears,
            int totalSemesters,
            AcademicPattern academicPattern,
            LocalDate effectiveFrom,
            LocalDate effectiveTo,
            AcademicStatus status,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record PhaseResponse(
            UUID id,
            UUID structureId,
            int sequenceNo,
            String phaseName,
            UUID qualificationId,
            String qualificationCode,
            String qualificationName,
            int startYear,
            int endYear,
            int startSemester,
            int endSemester,
            boolean exitQualificationAllowed,
            AcademicStatus status,
            long version) {}

    public record SessionResponse(
            UUID id,
            UUID universityId,
            String universityName,
            String sessionCode,
            String sessionName,
            LocalDate startDate,
            LocalDate endDate,
            boolean isCurrent,
            AcademicStatus status,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record AcademicYearResponse(
            UUID id,
            UUID structureId,
            int yearNumber,
            String yearName,
            UUID phaseId,
            String phaseName,
            AcademicStatus status) {}

    public record SemesterResponse(
            UUID id,
            UUID structureId,
            UUID academicYearId,
            int academicYearNumber,
            int semesterNumber,
            String semesterName,
            UUID phaseId,
            String phaseName,
            AcademicStatus status) {}
}
