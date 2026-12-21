package com.lms.exam.bean.request.proctoring.admitcardverification;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record AdmitCardReviewRequest(@NotNull @Min(0) Long version,
        @NotNull @Pattern(regexp = "APPROVED|REJECTED") String status,
        @NotBlank @Size(max = 2000) String notes) {}
