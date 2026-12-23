package com.lms.exam.bean.response.academic;

import com.fasterxml.jackson.databind.JsonNode;
import com.lms.exam.domain.academic.UniversityStatus;
import com.lms.exam.domain.academic.UniversityType;

import java.time.Instant;
import java.util.UUID;

public final class UniversityResponses {
    private UniversityResponses() {}

    public record UniversityResponse(
            UUID id,
            UUID organisationId,
            String code,
            String name,
            String shortName,
            String legalName,
            UniversityType universityType,
            Integer establishedYear,
            String accreditationBody,
            String accreditationGrade,
            String registrationNumber,
            String websiteUrl,
            String email,
            String phone,
            String addressLine1,
            String addressLine2,
            String city,
            String state,
            String postalCode,
            String country,
            String timezone,
            boolean isDefault,
            UniversityStatus status,
            UUID createdBy,
            UUID updatedBy,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record UniversityBrandingResponse(
            UUID universityId,
            String displayTitle,
            String tagline,
            String logoUrl,
            String bannerUrl,
            String emblemUrl,
            String faviconUrl,
            String primaryColor,
            String secondaryColor,
            String accentColor,
            String documentHeaderText,
            String documentFooterText,
            String admitCardFooterNote,
            String marksheetFooterNote,
            String signatoryName,
            String signatoryDesignation,
            String supportEmail,
            String supportPhone,
            UUID updatedBy,
            Instant createdAt,
            Instant updatedAt,
            long version) {}

    public record ActiveBrandingResponse(
            UUID universityId,
            String code,
            String name,
            String shortName,
            String timezone,
            String accreditationBody,
            String accreditationGrade,
            UniversityBrandingResponse branding) {}

    public record UniversityAuditResponse(
            UUID id,
            UUID universityId,
            UUID actorId,
            String action,
            JsonNode oldValues,
            JsonNode newValues,
            UUID correlationId,
            Instant occurredAt) {}
}
