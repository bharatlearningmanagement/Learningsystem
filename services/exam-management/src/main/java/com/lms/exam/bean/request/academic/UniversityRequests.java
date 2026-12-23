package com.lms.exam.bean.request.academic;

import com.lms.exam.domain.academic.UniversityStatus;
import com.lms.exam.domain.academic.UniversityType;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public final class UniversityRequests {
    private UniversityRequests() {}

    public record CreateUniversityRequest(
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 60) String shortName,
            @Size(max = 250) String legalName,
            @NotNull UniversityType universityType,
            @Min(1000) @Max(2200) Integer establishedYear,
            @Size(max = 120) String accreditationBody,
            @Size(max = 40) String accreditationGrade,
            @Size(max = 100) String registrationNumber,
            @Size(max = 500) String websiteUrl,
            @Email @Size(max = 200) String email,
            @Size(max = 50) String phone,
            @Size(max = 255) String addressLine1,
            @Size(max = 255) String addressLine2,
            @Size(max = 100) String city,
            @Size(max = 100) String state,
            @Size(max = 30) String postalCode,
            @Size(max = 100) String country,
            @NotBlank @Size(max = 80) String timezone,
            Boolean isDefault) {}

    public record UpdateUniversityRequest(
            @NotNull @Min(0) Long version,
            @NotBlank @Size(max = 50) String code,
            @NotBlank @Size(max = 200) String name,
            @Size(max = 60) String shortName,
            @Size(max = 250) String legalName,
            @NotNull UniversityType universityType,
            @Min(1000) @Max(2200) Integer establishedYear,
            @Size(max = 120) String accreditationBody,
            @Size(max = 40) String accreditationGrade,
            @Size(max = 100) String registrationNumber,
            @Size(max = 500) String websiteUrl,
            @Email @Size(max = 200) String email,
            @Size(max = 50) String phone,
            @Size(max = 255) String addressLine1,
            @Size(max = 255) String addressLine2,
            @Size(max = 100) String city,
            @Size(max = 100) String state,
            @Size(max = 30) String postalCode,
            @Size(max = 100) String country,
            @NotBlank @Size(max = 80) String timezone) {}

    public record VersionRequest(@NotNull @Min(0) Long version) {}

    public record StatusChangeRequest(
            @NotNull @Min(0) Long version,
            @NotNull UniversityStatus status) {}

    public record UpdateBrandingRequest(
            @NotNull @Min(0) Long version,
            @Size(max = 200) String displayTitle,
            @Size(max = 250) String tagline,
            @Size(max = 500) String logoUrl,
            @Size(max = 500) String bannerUrl,
            @Size(max = 500) String emblemUrl,
            @Size(max = 500) String faviconUrl,
            @NotBlank @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "Color must be a 6-digit hex value like #1E3A5F")
            String primaryColor,
            @NotBlank @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "Color must be a 6-digit hex value like #0F766E")
            String secondaryColor,
            @NotBlank @Pattern(regexp = "^#[0-9A-Fa-f]{6}$", message = "Color must be a 6-digit hex value like #D97706")
            String accentColor,
            @Size(max = 500) String documentHeaderText,
            @Size(max = 500) String documentFooterText,
            @Size(max = 1000) String admitCardFooterNote,
            @Size(max = 1000) String marksheetFooterNote,
            @Size(max = 150) String signatoryName,
            @Size(max = 150) String signatoryDesignation,
            @Email @Size(max = 200) String supportEmail,
            @Size(max = 50) String supportPhone) {}
}
