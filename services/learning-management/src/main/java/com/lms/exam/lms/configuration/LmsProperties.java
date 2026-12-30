package com.lms.exam.lms.configuration;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "app.lms")
public record LmsProperties(
        boolean strictEnrolmentValidation,
        boolean strictMasterValidation,
        @Min(1024) long maxFileSizeBytes,
        @NotBlank String allowedExtensions,
        @NotBlank String storagePath,
        @Min(1) @Max(100) int defaultPageSize,
        @Min(10) @Max(200) int maxPageSize,
        boolean requireAssignmentApproval
) {}
