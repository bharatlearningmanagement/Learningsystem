package com.lms.exam.bean.request.proctoring.incidentmanagement;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class IncidentRequests {
    private IncidentRequests() {}

    public record ReportRequest(@NotBlank @Size(max = 2000) String description) {}
    public record ReviewRequest(@NotNull @Min(0) Long version,
            @NotNull @Pattern(regexp = "UNDER_REVIEW|NEEDS_MORE_INFORMATION|DISMISSED|RESOLVED") String status,
            @NotBlank @Size(max = 2000) String notes) {}
}
