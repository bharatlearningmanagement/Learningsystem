package com.lms.exam.bean.response.academic;

import com.lms.exam.domain.academic.AcademicStatus;
import com.lms.exam.domain.academic.SubjectType;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

public final class SubjectResponses {
    private SubjectResponses() {}

    public record SubjectResponse(
            UUID id,
            UUID universityId,
            String universityName,
            String subjectCode,
            String subjectName,
            String description,
            SubjectType subjectType,
            BigDecimal defaultCredits,
            AcademicStatus status,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record MappingResponse(
            UUID id,
            UUID programmeStructureId,
            int structureVersion,
            UUID programmeId,
            String programmeName,
            UUID semesterId,
            int academicYearNumber,
            int semesterNumber,
            String semesterName,
            UUID phaseId,
            String phaseName,
            UUID subjectId,
            String subjectCode,
            String subjectCodeOverride,
            String effectiveSubjectCode,
            String subjectName,
            SubjectType subjectType,
            BigDecimal credits,
            boolean isMandatory,
            int mappingVersion,
            LocalDate effectiveFrom,
            LocalDate effectiveTo,
            AcademicStatus status,
            Instant createdAt,
            Instant updatedAt,
            long version) {}
}
