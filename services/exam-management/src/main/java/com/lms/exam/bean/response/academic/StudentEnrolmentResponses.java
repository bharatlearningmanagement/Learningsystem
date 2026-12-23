package com.lms.exam.bean.response.academic;

import com.lms.exam.domain.academic.StudentEnrolmentStatus;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class StudentEnrolmentResponses {
    private StudentEnrolmentResponses() {}

    public record StudentEnrolmentResponse(
            UUID id,
            UUID studentId,
            String enrolmentCode,
            UUID universityId,
            String universityCode,
            String universityName,
            UUID departmentId,
            String departmentName,
            UUID degreeId,
            String degreeCode,
            String degreeName,
            UUID programmeId,
            String programmeCode,
            String programmeName,
            UUID specialisationId,
            String specialisationName,
            UUID programmeOfferingId,
            UUID programmeStructureId,
            int structureVersion,
            int totalDurationYears,
            UUID admissionSessionId,
            String admissionSessionCode,
            LocalDate admissionDate,
            int currentAcademicYear,
            UUID currentSemesterId,
            int currentSemesterNumber,
            String currentSemesterName,
            String currentPhaseName,
            LocalDate expectedCompletionDate,
            int backlogCount,
            StudentEnrolmentStatus enrolmentStatus,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record ProgressionEntryResponse(
            UUID id,
            UUID enrolmentId,
            UUID academicSessionId,
            String sessionCode,
            Integer fromAcademicYear,
            UUID fromSemesterId,
            int toAcademicYear,
            UUID toSemesterId,
            String toSemesterName,
            String action,
            int backlogCount,
            String remarks,
            UUID actorId,
            Instant occurredAt) {}

    public record EligibilityResponse(
            UUID studentId,
            UUID programmeStructureId,
            UUID semesterId,
            boolean eligible,
            String reason,
            String enrolmentCode,
            StudentEnrolmentStatus enrolmentStatus,
            int backlogCount) {}
}
