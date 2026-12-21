package com.lms.exam.bean.request.enrollment;

import com.lms.exam.service.enrollment.EnrollmentService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.util.UUID;

public final class EnrollmentRequests {
    private EnrollmentRequests() {}

    public record ApplicationRequest(@NotNull UUID institutionId, @NotNull UUID courseId,
            @NotNull @Pattern(regexp = "[0-9]{4}-[0-9]{4}") String academicYear,
            @Min(1) @Max(30) int semester) {
        public EnrollmentService.Details details() {
            return new EnrollmentService.Details(institutionId, courseId, academicYear, semester);
        }
    }

    public record VersionRequest(@NotNull @Min(0) Long version) {}
    public record UpdateRequest(@NotNull @Min(0) Long version, @NotNull @Valid ApplicationRequest application) {}
    public record NameRequest(@NotBlank @Size(max = 150) String name) {}
    public record ReviewRequest(@NotNull @Min(0) Long version, @Size(max = 2000) String remarks) {}
}
