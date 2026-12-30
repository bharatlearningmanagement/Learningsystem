package com.lms.exam.service.academic;




import com.lms.exam.query.sql.JdbcUnifiedQueryBuilder;
import com.lms.exam.util.TextUtils;
import com.lms.exam.util.JdbcValueUtils;
import com.lms.exam.config.DomainConfigurationProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lms.exam.application.ApiException;
import com.lms.exam.bean.request.academic.UniversityRequests.CreateUniversityRequest;
import com.lms.exam.bean.request.academic.UniversityRequests.UpdateBrandingRequest;
import com.lms.exam.bean.request.academic.UniversityRequests.UpdateUniversityRequest;
import com.lms.exam.bean.response.academic.UniversityResponses.ActiveBrandingResponse;
import com.lms.exam.bean.response.academic.UniversityResponses.UniversityAuditResponse;
import com.lms.exam.bean.response.academic.UniversityResponses.UniversityBrandingResponse;
import com.lms.exam.bean.response.academic.UniversityResponses.UniversityResponse;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

@Service
@Transactional
public class UniversityMasterServiceImpl implements UniversityMasterService {
    private static final String DEFAULT_PRIMARY_COLOR = "#1E3A5F";
    private static final String DEFAULT_SECONDARY_COLOR = "#0F766E";
    private static final String DEFAULT_ACCENT_COLOR = "#D97706";

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public UniversityMasterServiceImpl(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Override
    public UniversityResponse create(UUID organisationId, UUID actorId, UUID correlationId,
                                     CreateUniversityRequest request) {
        String code = normalizeCode(request.code());
        String name = requireTrimmed(request.name(), "University name", 200);
        String timezone = validateTimezone(request.timezone());
        String websiteUrl = validateSafeUrl(request.websiteUrl(), "Website URL");

        boolean hasAnyDefault = Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM universities WHERE organisation_id = ? AND is_default = TRUE
                )
                """, Boolean.class, organisationId));
        boolean makeDefault = Boolean.TRUE.equals(request.isDefault()) || !hasAnyDefault;

        if (makeDefault && hasAnyDefault) {
            jdbc.update("""
                    UPDATE universities SET is_default = FALSE, updated_by = ?, version = version + 1
                    WHERE organisation_id = ? AND is_default = TRUE
                    """, actorId, organisationId);
        }

        UUID id = UUID.randomUUID();
        String slug = code.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        String tenantKey = (slug.isBlank() ? "tenant" : slug) + "-" + id.toString().substring(0, 8);
        try {
            jdbc.update("""
                    INSERT INTO universities (
                        id, organisation_id, tenant_key, code, name, short_name, legal_name, university_type,
                        established_year, accreditation_body, accreditation_grade, registration_number,
                        website_url, email, phone, address_line1, address_line2, city, state,
                        postal_code, country, timezone, is_default, status, created_by, updated_by
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                    """,
                    id, organisationId, tenantKey, code, name,
                    TextUtils.trimOrNull(request.shortName()), TextUtils.trimOrNull(request.legalName()),
                    request.universityType(), request.establishedYear(),
                    TextUtils.trimOrNull(request.accreditationBody()), TextUtils.trimOrNull(request.accreditationGrade()),
                    TextUtils.trimOrNull(request.registrationNumber()), websiteUrl,
                    TextUtils.trimOrNull(request.email()), TextUtils.trimOrNull(request.phone()),
                    TextUtils.trimOrNull(request.addressLine1()), TextUtils.trimOrNull(request.addressLine2()),
                    TextUtils.trimOrNull(request.city()), TextUtils.trimOrNull(request.state()),
                    TextUtils.trimOrNull(request.postalCode()), TextUtils.trimOrNull(request.country()),
                    timezone, makeDefault, actorId, actorId);
        } catch (DuplicateKeyException exception) {
            throw ApiException.conflict("A university with this code already exists");
        }

        jdbc.update("""
                INSERT INTO university_branding (
                    university_id, organisation_id, display_title, primary_color, secondary_color,
                    accent_color, document_header_text, support_email, support_phone, updated_by
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                id, organisationId, name, DEFAULT_PRIMARY_COLOR, DEFAULT_SECONDARY_COLOR,
                DEFAULT_ACCENT_COLOR, name, TextUtils.trimOrNull(request.email()), TextUtils.trimOrNull(request.phone()), actorId);

        UniversityResponse created = get(organisationId, id);
        writeAudit(organisationId, id, actorId, "CREATED", null, universityAuditNode(created), correlationId);
        return created;
    }

    @Override
    public UniversityResponse update(UUID organisationId, UUID universityId, UUID actorId, UUID correlationId,
                                     UpdateUniversityRequest request) {
        UniversityResponse current = lockUniversity(organisationId, universityId, request.version());
        String code = normalizeCode(request.code());
        String name = requireTrimmed(request.name(), "University name", 200);
        String timezone = validateTimezone(request.timezone());
        String websiteUrl = validateSafeUrl(request.websiteUrl(), "Website URL");

        try {
            jdbc.update("""
                    UPDATE universities SET
                        code = ?, name = ?, short_name = ?, legal_name = ?, university_type = ?,
                        established_year = ?, accreditation_body = ?, accreditation_grade = ?,
                        registration_number = ?, website_url = ?, email = ?, phone = ?,
                        address_line1 = ?, address_line2 = ?, city = ?, state = ?,
                        postal_code = ?, country = ?, timezone = ?, updated_by = ?, version = version + 1
                    WHERE id = ? AND organisation_id = ?
                    """,
                    code, name, TextUtils.trimOrNull(request.shortName()), TextUtils.trimOrNull(request.legalName()),
                    request.universityType(), request.establishedYear(),
                    TextUtils.trimOrNull(request.accreditationBody()), TextUtils.trimOrNull(request.accreditationGrade()),
                    TextUtils.trimOrNull(request.registrationNumber()), websiteUrl,
                    TextUtils.trimOrNull(request.email()), TextUtils.trimOrNull(request.phone()),
                    TextUtils.trimOrNull(request.addressLine1()), TextUtils.trimOrNull(request.addressLine2()),
                    TextUtils.trimOrNull(request.city()), TextUtils.trimOrNull(request.state()),
                    TextUtils.trimOrNull(request.postalCode()), TextUtils.trimOrNull(request.country()),
                    timezone, actorId, universityId, organisationId);
        } catch (DuplicateKeyException exception) {
            throw ApiException.conflict("A university with this code already exists");
        }

        UniversityResponse updated = get(organisationId, universityId);
        writeAudit(organisationId, universityId, actorId, "UPDATED",
                universityAuditNode(current), universityAuditNode(updated), correlationId);
        return updated;
    }

    @Override
    @Transactional(readOnly = true)
    public UniversityResponse get(UUID organisationId, UUID universityId) {
        List<UniversityResponse> rows = jdbc.query("""
                SELECT * FROM universities WHERE organisation_id = ? AND id = ?
                """, this::mapUniversity, organisationId, universityId);
        if (rows.isEmpty()) throw ApiException.notFound("University");
        return rows.getFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<UniversityResponse> list(UUID organisationId, String status, String query,
                                         int page, int size) {
        long offset = validatePagination(page, size);
        StringBuilder where = new StringBuilder(" WHERE organisation_id = ?");
        List<Object> params = new ArrayList<>();
        params.add(organisationId);
        if (status != null) {
            where.append(" AND status = ?");
            params.add(status);
        }
        String trimmedQuery = TextUtils.trimOrNull(query);
        if (trimmedQuery != null) {
            String pattern = "%" + JdbcUnifiedQueryBuilder.escapeLike(trimmedQuery.toLowerCase(Locale.ROOT)) + "%";
            where.append(" AND (lower(code) LIKE ? ESCAPE '\\' OR lower(name) LIKE ? ESCAPE '\\' OR lower(COALESCE(short_name, '')) LIKE ? ESCAPE '\\')");
            params.add(pattern);
            params.add(pattern);
            params.add(pattern);
        }

        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM universities" + where,
                Long.class, params.toArray());
        List<Object> dataParams = new ArrayList<>(params);
        dataParams.add(size);
        dataParams.add(offset);
        List<UniversityResponse> content = jdbc.query(
                "SELECT * FROM universities" + where + " ORDER BY is_default DESC, lower(name), id LIMIT ? OFFSET ?",
                this::mapUniversity, dataParams.toArray());
        return new PageImpl<>(content, PageRequest.of(page, size), total == null ? 0 : total);
    }

    @Override
    public UniversityResponse setDefault(UUID organisationId, UUID universityId, UUID actorId,
                                         UUID correlationId, long version) {
        UniversityResponse current = lockUniversity(organisationId, universityId, version);
        if (!"ACTIVE".equals(current.status())) {
            throw ApiException.conflict("Only an active university can be set as default");
        }
        if (current.isDefault()) {
            return current;
        }
        jdbc.update("""
                UPDATE universities SET is_default = FALSE, updated_by = ?, version = version + 1
                WHERE organisation_id = ? AND is_default = TRUE AND id <> ?
                """, actorId, organisationId, universityId);
        jdbc.update("""
                UPDATE universities SET is_default = TRUE, updated_by = ?, version = version + 1
                WHERE organisation_id = ? AND id = ?
                """, actorId, organisationId, universityId);
        UniversityResponse updated = get(organisationId, universityId);
        writeAudit(organisationId, universityId, actorId, "SET_DEFAULT",
                universityAuditNode(current), universityAuditNode(updated), correlationId);
        return updated;
    }

    @Override
    public UniversityResponse changeStatus(UUID organisationId, UUID universityId, UUID actorId,
                                           UUID correlationId, long version, String status) {
        UniversityResponse current = lockUniversity(organisationId, universityId, version);
        if (current.status() == status) {
            return current;
        }
        if ("INACTIVE".equals(status) && current.isDefault()) {
            throw ApiException.conflict(
                    "Cannot deactivate the default university. Set another active university as default first.");
        }
        jdbc.update("""
                UPDATE universities SET status = ?, updated_by = ?, version = version + 1
                WHERE organisation_id = ? AND id = ?
                """, status, actorId, organisationId, universityId);
        UniversityResponse updated = get(organisationId, universityId);
        String action = "ACTIVE".equals(status) ? "ACTIVATED" : "DEACTIVATED";
        writeAudit(organisationId, universityId, actorId, action,
                universityAuditNode(current), universityAuditNode(updated), correlationId);
        return updated;
    }

    @Override
    @Transactional(readOnly = true)
    public UniversityBrandingResponse getBranding(UUID organisationId, UUID universityId) {
        get(organisationId, universityId);
        List<UniversityBrandingResponse> rows = jdbc.query("""
                SELECT * FROM university_branding WHERE organisation_id = ? AND university_id = ?
                """, this::mapBranding, organisationId, universityId);
        if (rows.isEmpty()) throw ApiException.notFound("University branding");
        return rows.getFirst();
    }

    @Override
    public UniversityBrandingResponse updateBranding(UUID organisationId, UUID universityId, UUID actorId,
                                                     UUID correlationId, UpdateBrandingRequest request) {
        get(organisationId, universityId);
        List<UniversityBrandingResponse> locked = jdbc.query("""
                SELECT * FROM university_branding
                WHERE organisation_id = ? AND university_id = ? FOR UPDATE
                """, this::mapBranding, organisationId, universityId);
        if (locked.isEmpty()) throw ApiException.notFound("University branding");
        UniversityBrandingResponse current = locked.getFirst();
        if (current.version() != request.version()) {
            throw ApiException.conflict("University branding has changed; reload and try again");
        }

        String logoUrl = validateSafeUrl(request.logoUrl(), "Logo URL");
        String bannerUrl = validateSafeUrl(request.bannerUrl(), "Banner URL");
        String emblemUrl = validateSafeUrl(request.emblemUrl(), "Emblem URL");
        String faviconUrl = validateSafeUrl(request.faviconUrl(), "Favicon URL");
        String primaryColor = normalizeHexColor(request.primaryColor(), "Primary color");
        String secondaryColor = normalizeHexColor(request.secondaryColor(), "Secondary color");
        String accentColor = normalizeHexColor(request.accentColor(), "Accent color");

        jdbc.update("""
                UPDATE university_branding SET
                    display_title = ?, tagline = ?, logo_url = ?, banner_url = ?, emblem_url = ?, favicon_url = ?,
                    primary_color = ?, secondary_color = ?, accent_color = ?,
                    document_header_text = ?, document_footer_text = ?,
                    admit_card_footer_note = ?, marksheet_footer_note = ?,
                    signatory_name = ?, signatory_designation = ?,
                    support_email = ?, support_phone = ?,
                    updated_by = ?, version = version + 1
                WHERE organisation_id = ? AND university_id = ?
                """,
                TextUtils.trimOrNull(request.displayTitle()), TextUtils.trimOrNull(request.tagline()),
                logoUrl, bannerUrl, emblemUrl, faviconUrl,
                primaryColor, secondaryColor, accentColor,
                TextUtils.trimOrNull(request.documentHeaderText()), TextUtils.trimOrNull(request.documentFooterText()),
                TextUtils.trimOrNull(request.admitCardFooterNote()), TextUtils.trimOrNull(request.marksheetFooterNote()),
                TextUtils.trimOrNull(request.signatoryName()), TextUtils.trimOrNull(request.signatoryDesignation()),
                TextUtils.trimOrNull(request.supportEmail()), TextUtils.trimOrNull(request.supportPhone()),
                actorId, organisationId, universityId);

        UniversityBrandingResponse updated = getBranding(organisationId, universityId);
        writeAudit(organisationId, universityId, actorId, "BRANDING_UPDATED",
                brandingAuditNode(current), brandingAuditNode(updated), correlationId);
        return updated;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ActiveBrandingResponse> getActiveBranding(UUID organisationId) {
        List<UniversityResponse> defaults = jdbc.query("""
                SELECT * FROM universities
                WHERE organisation_id = ? AND status = 'ACTIVE'
                ORDER BY is_default DESC, created_at ASC, id ASC
                LIMIT 1
                """, this::mapUniversity, organisationId);
        if (defaults.isEmpty()) {
            return Optional.empty();
        }
        UniversityResponse uni = defaults.getFirst();
        List<UniversityBrandingResponse> brandingRows = jdbc.query("""
                SELECT * FROM university_branding WHERE organisation_id = ? AND university_id = ?
                """, this::mapBranding, organisationId, uni.id());
        if (brandingRows.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(new ActiveBrandingResponse(
                uni.id(), uni.code(), uni.name(), uni.shortName(), uni.timezone(),
                uni.accreditationBody(), uni.accreditationGrade(), brandingRows.getFirst()));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<UniversityAuditResponse> auditLogs(UUID organisationId, UUID universityId, int page, int size) {
        get(organisationId, universityId);
        long offset = validatePagination(page, size);
        Long total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM university_audit_logs WHERE organisation_id = ? AND university_id = ?
                """, Long.class, organisationId, universityId);
        List<UniversityAuditResponse> rows = jdbc.query("""
                SELECT id, university_id, actor_id, action, old_values::text, new_values::text,
                       correlation_id, occurred_at
                FROM university_audit_logs
                WHERE organisation_id = ? AND university_id = ?
                ORDER BY occurred_at DESC, id DESC
                LIMIT ? OFFSET ?
                """, (rs, rowNum) -> new UniversityAuditResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("university_id", UUID.class),
                rs.getObject("actor_id", UUID.class),
                rs.getString("action"),
                parseJson(rs.getString("old_values")),
                parseJson(rs.getString("new_values")),
                rs.getObject("correlation_id", UUID.class),
                JdbcValueUtils.toInstant(rs, "occurred_at")), organisationId, universityId, size, offset);
        return new PageImpl<>(rows, PageRequest.of(page, size), total == null ? 0 : total);
    }

    private UniversityResponse lockUniversity(UUID organisationId, UUID universityId, long version) {
        List<UniversityResponse> rows = jdbc.query("""
                SELECT * FROM universities WHERE organisation_id = ? AND id = ? FOR UPDATE
                """, this::mapUniversity, organisationId, universityId);
        if (rows.isEmpty()) throw ApiException.notFound("University");
        UniversityResponse current = rows.getFirst();
        if (current.version() != version) {
            throw ApiException.conflict("University record has changed; reload and try again");
        }
        return current;
    }

    private void writeAudit(UUID organisationId, UUID universityId, UUID actorId, String action,
                            ObjectNode oldValues, ObjectNode newValues, UUID correlationId) {
        jdbc.update("""
                INSERT INTO university_audit_logs (
                    id, organisation_id, university_id, actor_id, action,
                    old_values, new_values, correlation_id
                ) VALUES (?, ?, ?, ?, ?, CAST(? AS jsonb), CAST(? AS jsonb), ?)
                """,
                UUID.randomUUID(), organisationId, universityId, actorId, action,
                toJson(oldValues), toJson(newValues), correlationId);
    }

    private ObjectNode universityAuditNode(UniversityResponse u) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("code", u.code());
        node.put("name", u.name());
        node.put("universityType", u.universityType());
        node.put("timezone", u.timezone());
        node.put("isDefault", u.isDefault());
        node.put("status", u.status());
        if (u.shortName() != null) node.put("shortName", u.shortName());
        if (u.legalName() != null) node.put("legalName", u.legalName());
        if (u.establishedYear() != null) node.put("establishedYear", u.establishedYear());
        if (u.accreditationBody() != null) node.put("accreditationBody", u.accreditationBody());
        if (u.accreditationGrade() != null) node.put("accreditationGrade", u.accreditationGrade());
        if (u.registrationNumber() != null) node.put("registrationNumber", u.registrationNumber());
        if (u.websiteUrl() != null) node.put("websiteUrl", u.websiteUrl());
        if (u.email() != null) node.put("email", u.email());
        if (u.phone() != null) node.put("phone", u.phone());
        if (u.city() != null) node.put("city", u.city());
        if (u.state() != null) node.put("state", u.state());
        if (u.country() != null) node.put("country", u.country());
        return node;
    }

    private ObjectNode brandingAuditNode(UniversityBrandingResponse b) {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("primaryColor", b.primaryColor());
        node.put("secondaryColor", b.secondaryColor());
        node.put("accentColor", b.accentColor());
        if (b.displayTitle() != null) node.put("displayTitle", b.displayTitle());
        if (b.tagline() != null) node.put("tagline", b.tagline());
        if (b.logoUrl() != null) node.put("logoUrl", b.logoUrl());
        if (b.bannerUrl() != null) node.put("bannerUrl", b.bannerUrl());
        if (b.emblemUrl() != null) node.put("emblemUrl", b.emblemUrl());
        if (b.faviconUrl() != null) node.put("faviconUrl", b.faviconUrl());
        if (b.documentHeaderText() != null) node.put("documentHeaderText", b.documentHeaderText());
        if (b.documentFooterText() != null) node.put("documentFooterText", b.documentFooterText());
        if (b.signatoryName() != null) node.put("signatoryName", b.signatoryName());
        if (b.signatoryDesignation() != null) node.put("signatoryDesignation", b.signatoryDesignation());
        if (b.supportEmail() != null) node.put("supportEmail", b.supportEmail());
        return node;
    }

    private UniversityResponse mapUniversity(ResultSet rs, int rowNum) throws SQLException {
        Integer establishedYear = rs.getObject("established_year", Integer.class);
        return new UniversityResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("organisation_id", UUID.class),
                rs.getString("code"),
                rs.getString("name"),
                rs.getString("short_name"),
                rs.getString("legal_name"),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.UNIVERSITY_TYPE, rs.getString("university_type")),
                establishedYear,
                rs.getString("accreditation_body"),
                rs.getString("accreditation_grade"),
                rs.getString("registration_number"),
                rs.getString("website_url"),
                rs.getString("email"),
                rs.getString("phone"),
                rs.getString("address_line1"),
                rs.getString("address_line2"),
                rs.getString("city"),
                rs.getString("state"),
                rs.getString("postal_code"),
                rs.getString("country"),
                rs.getString("timezone"),
                rs.getBoolean("is_default"),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.UNIVERSITY_STATUS, rs.getString("status")),
                rs.getObject("created_by", UUID.class),
                rs.getObject("updated_by", UUID.class),
                JdbcValueUtils.toInstant(rs, "created_at"),
                JdbcValueUtils.toInstant(rs, "updated_at"),
                rs.getLong("version"));
    }

    private UniversityBrandingResponse mapBranding(ResultSet rs, int rowNum) throws SQLException {
        return new UniversityBrandingResponse(
                rs.getObject("university_id", UUID.class),
                rs.getString("display_title"),
                rs.getString("tagline"),
                rs.getString("logo_url"),
                rs.getString("banner_url"),
                rs.getString("emblem_url"),
                rs.getString("favicon_url"),
                rs.getString("primary_color"),
                rs.getString("secondary_color"),
                rs.getString("accent_color"),
                rs.getString("document_header_text"),
                rs.getString("document_footer_text"),
                rs.getString("admit_card_footer_note"),
                rs.getString("marksheet_footer_note"),
                rs.getString("signatory_name"),
                rs.getString("signatory_designation"),
                rs.getString("support_email"),
                rs.getString("support_phone"),
                rs.getObject("updated_by", UUID.class),
                JdbcValueUtils.toInstant(rs, "created_at"),
                JdbcValueUtils.toInstant(rs, "updated_at"),
                rs.getLong("version"));
    }

    private static String normalizeCode(String code) {
        String trimmed = requireTrimmed(code, "University code", 50);
        if (!trimmed.matches("^[A-Za-z0-9][A-Za-z0-9_-]*$")) {
            throw ApiException.badRequest(
                    "University code must start with a letter or digit and contain only letters, digits, '-' or '_'");
        }
        return trimmed.toUpperCase(Locale.ROOT);
    }

    private static String requireTrimmed(String value, String label, int maxLength) {
        if (value == null || value.isBlank()) {
            throw ApiException.badRequest(label + " is required");
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw ApiException.badRequest(label + " must not exceed " + maxLength + " characters");
        }
        return trimmed;
    }
private static String validateTimezone(String timezone) {
        String trimmed = requireTrimmed(timezone, "Timezone", 80);
        try {
            return ZoneId.of(trimmed).getId();
        } catch (Exception exception) {
            throw ApiException.badRequest("Timezone must be a valid IANA time zone identifier (e.g., Asia/Kolkata, UTC)");
        }
    }

    private static String validateSafeUrl(String rawUrl, String label) {
        String trimmed = TextUtils.trimOrNull(rawUrl);
        if (trimmed == null) return null;
        if (trimmed.startsWith("/") && !trimmed.startsWith("//")) {
            return trimmed;
        }
        try {
            URI uri = URI.create(trimmed);
            String scheme = uri.getScheme();
            if (scheme == null || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))
                    || uri.getHost() == null || uri.getHost().isBlank()) {
                throw ApiException.badRequest(label + " must be an http(s) URL or a relative path starting with '/'");
            }
            return trimmed;
        } catch (IllegalArgumentException exception) {
            throw ApiException.badRequest(label + " is not a valid URL");
        }
    }

    private static String normalizeHexColor(String color, String label) {
        String trimmed = requireTrimmed(color, label, 7);
        if (!trimmed.matches("^#[0-9A-Fa-f]{6}$")) {
            throw ApiException.badRequest(label + " must be a 6-digit hex value like #1E3A5F");
        }
        return trimmed.toUpperCase(Locale.ROOT);
    }

    private static long validatePagination(int page, int size) {
        if (page < 0 || size < 1 || size > 100) {
            throw ApiException.badRequest("page must be >= 0 and size must be from 1 to 100");
        }
        return (long) page * size;
    }

    private String toJson(ObjectNode node) {
        if (node == null) return null;
        try {
            return objectMapper.writeValueAsString(node);
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to serialize university audit payload", exception);
        }
    }

    private JsonNode parseJson(String json) {
        if (json == null || json.isBlank()) return null;
        try {
            return objectMapper.readTree(json);
        } catch (JsonProcessingException exception) {
            return null;
        }
    }
}
