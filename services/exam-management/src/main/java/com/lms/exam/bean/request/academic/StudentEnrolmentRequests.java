package com.lms.exam.bean.request.academic;

import com.lms.exam.domain.academic.StudentEnrolmentStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.LocalDate;
import java.util.UUID;

public final class StudentEnrolmentRequests {
    private StudentEnrolmentRequests() {}

    public record CreateEnrolmentRequest(
            @NotNull UUID studentId,
            @NotNull UUID universityId,
            @NotNull UUID programmeOfferingId,
            @NotNull UUID programmeStructureId,
            @NotNull UUID admissionSessionId,
            @NotNull LocalDate admissionDate,
            UUID initialSemesterId,
            LocalDate expectedCompletionDate) {}

    public record PromoteRequest(
            @NotNull @Min(0) Long version,
            @NotNull UUID targetSessionId,
            @NotNull UUID targetSemesterId,
            @Min(0) Integer backlogCount,
            @Size(max = 1000) String remarks) {}

    public record UpdateBacklogsRequest(
            @NotNull @Min(0) Long version,
            @Min(0) int backlogCount,
            @Size(max = 1000) String remarks) {}

    public record EnrolmentStatusRequest(
            @NotNull @Min(0) Long version,
            @NotNull StudentEnrolmentStatus status,
            @Size(max = 1000) String remarks) {}
}
