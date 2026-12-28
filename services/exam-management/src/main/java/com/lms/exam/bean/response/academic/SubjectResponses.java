package com.lms.exam.bean.response.academic;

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
            String subjectType,
            BigDecimal defaultCredits,
            String status,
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
            String subjectType,
            BigDecimal credits,
            boolean isMandatory,
            int mappingVersion,
            LocalDate effectiveFrom,
            LocalDate effectiveTo,
            String status,
            Instant createdAt,
            Instant updatedAt,
            long version) {}
}
