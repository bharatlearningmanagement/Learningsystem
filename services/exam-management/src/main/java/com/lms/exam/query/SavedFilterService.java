package com.lms.exam.query;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.exam.application.ApiException;
import com.lms.exam.query.model.UnifiedQueryRequest;
import com.lms.exam.query.validation.UnifiedQueryValidator;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.*;

@Service
public class SavedFilterService {

    public record SavedFilterPresetView(
            UUID id,
            UUID ownerUserId,
            UUID universityId,
            String moduleKey,
            String pageKey,
            String resourceKey,
            String presetName,
            Object query,
            boolean isDefault,
            boolean isShared,
            boolean ownedByCaller,
            List<String> sharedWithRoles,
            Instant createdAt,
            Instant updatedAt
    ) {}

    public record SavePresetRequest(
            String moduleKey,
            String pageKey,
            String resourceKey,
            String presetName,
            UnifiedQueryRequest query,
            boolean isDefault,
            boolean isShared,
            List<String> sharedWithRoles
    ) {}

    private final JdbcTemplate jdbc;
    private final ObjectMapper mapper;
    private final ExamQuerySchemas schemas;
    private final ExamQueryProperties properties;
    private final UnifiedQueryValidator validator = new UnifiedQueryValidator();

    public SavedFilterService(
            JdbcTemplate jdbc,
            ObjectMapper mapper,
            ExamQuerySchemas schemas,
            ExamQueryProperties properties
    ) {
        this.jdbc = jdbc;
        this.mapper = mapper;
        this.schemas = schemas;
        this.properties = properties;
    }

    public List<SavedFilterPresetView> listForPage(
            UUID callerId, UUID orgId, UUID universityId, Set<String> callerRoles, String pageKey
    ) {
        String sql = """
                SELECT id, owner_user_id, university_id, module_key, page_key, resource_key,
                       preset_name, query_json::text, is_default, is_shared,
                       shared_with_roles::text, created_at, updated_at
                FROM saved_filter_presets
                WHERE organisation_id = ?
                  AND page_key = ?
                  AND (university_id IS NULL OR university_id = ?)
                  AND (owner_user_id = ? OR is_shared = TRUE)
                ORDER BY is_default DESC, (owner_user_id = ?) DESC, updated_at DESC
                """;
        List<SavedFilterPresetView> all = jdbc.query(sql, (rs, rn) -> {
            UUID owner = rs.getObject("owner_user_id", UUID.class);
            boolean owned = callerId.equals(owner);
            List<String> roles = parseStringList(rs.getString("shared_with_roles"));
            if (!owned && !roles.isEmpty() && callerRoles.stream().noneMatch(roles::contains)) {
                return null;
            }
            return new SavedFilterPresetView(
                    rs.getObject("id", UUID.class),
                    owner,
                    rs.getObject("university_id", UUID.class),
                    rs.getString("module_key"),
                    rs.getString("page_key"),
                    rs.getString("resource_key"),
                    rs.getString("preset_name"),
                    parseQueryJson(rs.getString("query_json")),
                    rs.getBoolean("is_default"),
                    rs.getBoolean("is_shared"),
                    owned,
                    roles,
                    toInstant(rs.getTimestamp("created_at")),
                    toInstant(rs.getTimestamp("updated_at"))
            );
        }, orgId, pageKey, universityId, callerId, callerId);
        return all.stream().filter(Objects::nonNull).toList();
    }

    @Transactional
    public SavedFilterPresetView create(
            UUID callerId, UUID orgId, UUID universityId, Set<String> callerRoles, SavePresetRequest req
    ) {
        validateBasic(req);
        // Validate embedded query against schema if resource is registered locally in exam-management
        schemas.find(req.resourceKey()).ifPresent(def ->
                validator.validateQuery(req.query(), def.schema(), callerRoles, properties.toSettings())
        );

        Long existingCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM saved_filter_presets WHERE owner_user_id = ? AND organisation_id = ? AND page_key = ?",
                Long.class, callerId, orgId, req.pageKey().trim()
        );
        int maxPresets = properties.getSavedFilterMaxPerPage();
        if (existingCount != null && existingCount >= maxPresets) {
            throw ApiException.badRequest("Maximum of " + maxPresets + " saved filter presets reached for this page");
        }

        if (req.isDefault()) {
            clearDefaults(callerId, orgId, universityId, req.pageKey().trim());
        }

        UUID id = UUID.randomUUID();
        String queryJson = writeJson(req.query() == null ? UnifiedQueryRequest.empty() : req.query());
        String rolesJson = writeJson(req.sharedWithRoles() == null ? List.of() : req.sharedWithRoles());
        Instant now = Instant.now();

        jdbc.update("""
                INSERT INTO saved_filter_presets
                (id, owner_user_id, organisation_id, university_id, module_key, page_key, resource_key,
                 preset_name, query_json, is_default, is_shared, shared_with_roles, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?::jsonb, ?, ?, ?::jsonb, ?, ?)
                """,
                id, callerId, orgId, universityId,
                req.moduleKey().trim(), req.pageKey().trim(), req.resourceKey().trim(),
                req.presetName().trim(), queryJson, req.isDefault(), req.isShared(), rolesJson,
                Timestamp.from(now), Timestamp.from(now)
        );
        return getById(id, callerId, orgId);
    }

    @Transactional
    public SavedFilterPresetView update(
            UUID id, UUID callerId, UUID orgId, UUID universityId, Set<String> callerRoles, SavePresetRequest req
    ) {
        SavedFilterPresetView existing = getById(id, callerId, orgId);
        if (!existing.ownedByCaller()) {
            throw ApiException.forbidden("Only the owner can update this saved filter preset");
        }
        validateBasic(req);
        schemas.find(req.resourceKey()).ifPresent(def ->
                validator.validateQuery(req.query(), def.schema(), callerRoles, properties.toSettings())
        );

        if (req.isDefault()) {
            clearDefaults(callerId, orgId, existing.universityId() != null ? existing.universityId() : universityId, existing.pageKey());
        }
        String queryJson = writeJson(req.query() == null ? UnifiedQueryRequest.empty() : req.query());
        String rolesJson = writeJson(req.sharedWithRoles() == null ? List.of() : req.sharedWithRoles());
        jdbc.update("""
                UPDATE saved_filter_presets
                SET preset_name = ?, query_json = ?::jsonb, is_default = ?, is_shared = ?,
                    shared_with_roles = ?::jsonb, updated_at = ?, version = version + 1
                WHERE id = ? AND owner_user_id = ? AND organisation_id = ?
                """,
                req.presetName().trim(), queryJson, req.isDefault(), req.isShared(), rolesJson,
                Timestamp.from(Instant.now()), id, callerId, orgId
        );
        return getById(id, callerId, orgId);
    }

    @Transactional
    public SavedFilterPresetView setDefault(UUID id, UUID callerId, UUID orgId) {
        SavedFilterPresetView existing = getById(id, callerId, orgId);
        if (!existing.ownedByCaller()) {
            throw ApiException.forbidden("Only the owner can set default on this preset");
        }
        clearDefaults(callerId, orgId, existing.universityId(), existing.pageKey());
        jdbc.update("""
                UPDATE saved_filter_presets
                SET is_default = TRUE, updated_at = ?, version = version + 1
                WHERE id = ? AND owner_user_id = ? AND organisation_id = ?
                """, Timestamp.from(Instant.now()), id, callerId, orgId);
        return getById(id, callerId, orgId);
    }

    @Transactional
    public void delete(UUID id, UUID callerId, UUID orgId) {
        SavedFilterPresetView existing = getById(id, callerId, orgId);
        if (!existing.ownedByCaller()) {
            throw ApiException.forbidden("Only the owner can delete this saved filter preset");
        }
        jdbc.update("DELETE FROM saved_filter_presets WHERE id = ? AND owner_user_id = ? AND organisation_id = ?",
                id, callerId, orgId);
    }

    private SavedFilterPresetView getById(UUID id, UUID callerId, UUID orgId) {
        List<SavedFilterPresetView> rows = jdbc.query("""
                SELECT id, owner_user_id, university_id, module_key, page_key, resource_key,
                       preset_name, query_json::text, is_default, is_shared,
                       shared_with_roles::text, created_at, updated_at
                FROM saved_filter_presets WHERE id = ? AND organisation_id = ?
                """,
                (rs, rn) -> {
                    UUID owner = rs.getObject("owner_user_id", UUID.class);
                    return new SavedFilterPresetView(
                            rs.getObject("id", UUID.class),
                            owner,
                            rs.getObject("university_id", UUID.class),
                            rs.getString("module_key"),
                            rs.getString("page_key"),
                            rs.getString("resource_key"),
                            rs.getString("preset_name"),
                            parseQueryJson(rs.getString("query_json")),
                            rs.getBoolean("is_default"),
                            rs.getBoolean("is_shared"),
                            callerId.equals(owner),
                            parseStringList(rs.getString("shared_with_roles")),
                            toInstant(rs.getTimestamp("created_at")),
                            toInstant(rs.getTimestamp("updated_at"))
                    );
                }, id, orgId);
        if (rows.isEmpty()) throw ApiException.notFound("Saved filter preset");
        return rows.getFirst();
    }

    private void clearDefaults(UUID ownerId, UUID orgId, UUID uniId, String pageKey) {
        if (uniId == null) {
            jdbc.update("""
                    UPDATE saved_filter_presets SET is_default = FALSE
                    WHERE owner_user_id = ? AND organisation_id = ? AND university_id IS NULL AND page_key = ? AND is_default = TRUE
                    """, ownerId, orgId, pageKey);
        } else {
            jdbc.update("""
                    UPDATE saved_filter_presets SET is_default = FALSE
                    WHERE owner_user_id = ? AND organisation_id = ? AND university_id = ? AND page_key = ? AND is_default = TRUE
                    """, ownerId, orgId, uniId, pageKey);
        }
    }

    private void validateBasic(SavePresetRequest req) {
        if (req == null || req.presetName() == null || req.presetName().isBlank()) {
            throw ApiException.badRequest("Preset name is required");
        }
        if (req.pageKey() == null || req.pageKey().isBlank() || req.resourceKey() == null || req.resourceKey().isBlank()) {
            throw ApiException.badRequest("pageKey and resourceKey are required");
        }
        if (req.presetName().trim().length() > 120) {
            throw ApiException.badRequest("Preset name must be <= 120 characters");
        }
    }

    private String writeJson(Object obj) {
        try { return mapper.writeValueAsString(obj); }
        catch (Exception ex) { throw ApiException.badRequest("Invalid JSON structure: " + ex.getMessage()); }
    }

    private Object parseQueryJson(String json) {
        try { return mapper.readValue(json, Map.class); }
        catch (Exception ex) { return Map.of(); }
    }

    @SuppressWarnings("unchecked")
    private List<String> parseStringList(String json) {
        if (json == null || json.isBlank()) return List.of();
        try { return mapper.readValue(json, List.class); }
        catch (Exception ex) { return List.of(); }
    }

    private static Instant toInstant(Timestamp ts) { return ts == null ? null : ts.toInstant(); }
}
