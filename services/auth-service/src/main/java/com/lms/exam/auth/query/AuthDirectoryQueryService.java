package com.lms.exam.auth.query;

import com.lms.exam.auth.crypto.CryptoService;
import com.lms.exam.auth.entity.Role;
import com.lms.exam.query.config.QueryFrameworkSettings;
import com.lms.exam.query.export.*;
import com.lms.exam.query.metadata.FieldMetadata;
import com.lms.exam.query.metadata.ResolvedFilterMetadataResponse;
import com.lms.exam.query.metadata.ResourceQuerySchema;
import com.lms.exam.query.model.*;
import com.lms.exam.query.sql.InMemoryUnifiedQueryEvaluator;
import com.lms.exam.query.validation.QueryValidationException;
import com.lms.exam.query.validation.UnifiedQueryValidator;
import com.lms.exam.query.validation.ValidatedExport;
import com.lms.exam.query.validation.ValidatedQuery;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneId;
import java.util.*;

/**
 * Unified Search, Filter, Date Range, Count, Pagination, and Export over AES-GCM decrypted auth_db.users.
 * Decrypts in-memory using CryptoService so search/sort/export behave identically while preserving random-IV ciphertext in PostgreSQL.
 */
@Service
public class AuthDirectoryQueryService {

    private static final Logger log = LoggerFactory.getLogger(AuthDirectoryQueryService.class);

    public record AuthUserDirectoryRow(
            UUID id,
            String fullName,
            String email,
            String username,
            String phone,
            String role,
            boolean active,
            Instant createdAt
    ) {}

    private static final Set<String> EXPORT_ADMIN_ROLES = Set.of(
            "PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN",
            "UNIVERSITY_ADMIN", "ADMIN", "EXAM_CONTROLLER", "DEPARTMENT_ADMIN"
    );

    private final JdbcTemplate jdbc;
    private final CryptoService crypto;
    private final UnifiedQueryValidator validator = new UnifiedQueryValidator();
    private final QueryFrameworkSettings settings = QueryFrameworkSettings.defaults();
    private final ResourceQuerySchema adminUsersSchema;
    private final ResourceQuerySchema studentsSchema;

    public AuthDirectoryQueryService(JdbcTemplate jdbc, CryptoService crypto) {
        this.jdbc = jdbc;
        this.crypto = crypto;
        List<String> roleEnums = Arrays.stream(Role.values()).map(Enum::name).toList();
        List<FieldMetadata> commonFields = List.of(
                FieldMetadata.builder("fullName", "Full Name", FilterDataType.TEXT).searchable(true).build(),
                FieldMetadata.builder("email", "Email ID", FilterDataType.TEXT).searchable(true).build(),
                FieldMetadata.builder("username", "Username", FilterDataType.TEXT).searchable(true).build(),
                FieldMetadata.builder("phone", "Phone", FilterDataType.TEXT).searchable(true).sortable(false).build(),
                FieldMetadata.builder("role", "Primary Role", FilterDataType.ENUM).enumValues(roleEnums).build(),
                FieldMetadata.builder("active", "Active Account", FilterDataType.BOOLEAN).build(),
                FieldMetadata.builder("createdAt", "Created Date", FilterDataType.DATE_TIME).dateRangeSupported(true).build()
        );
        this.adminUsersSchema = new ResourceQuerySchema(
                "auth-users", "Auth Account Directory", "email", SortDirection.ASC, false,
                Set.of(ExportFormat.CSV, ExportFormat.XLSX, ExportFormat.PDF), commonFields
        );
        this.studentsSchema = new ResourceQuerySchema(
                "auth-students", "Registered Student Accounts", "fullName", SortDirection.ASC, false,
                Set.of(ExportFormat.CSV, ExportFormat.XLSX, ExportFormat.PDF), commonFields
        );
    }

    public ResolvedFilterMetadataResponse metadata(boolean studentsOnly, String actorRole) {
        ResourceQuerySchema schema = studentsOnly ? studentsSchema : adminUsersSchema;
        return schema.toMetadataResponse(Set.of(actorRole), settings, EXPORT_ADMIN_ROLES.contains(actorRole));
    }

    public UnifiedQueryResponse<AuthUserDirectoryRow> query(
            boolean studentsOnly,
            UnifiedQueryRequest request,
            String actorRole
    ) {
        ResourceQuerySchema schema = studentsOnly ? studentsSchema : adminUsersSchema;
        ValidatedQuery vq = validator.validateQuery(request, schema, Set.of(actorRole), settings);
        List<AuthUserDirectoryRow> authorized = loadDecryptedRows(studentsOnly);
        List<AuthUserDirectoryRow> filtered = InMemoryUnifiedQueryEvaluator.filterAndSort(
                authorized, vq, AuthDirectoryQueryService::extractField, r -> r.id().toString()
        );
        List<AuthUserDirectoryRow> pageRows = InMemoryUnifiedQueryEvaluator.slicePage(filtered, vq.page(), vq.size());
        return UnifiedQueryResponse.of(
                pageRows, filtered.size(), vq.page(), vq.size(),
                vq.sortConditions(), vq.queryDigest(), vq.evaluatedAt()
        );
    }

    public CountResponse count(boolean studentsOnly, UnifiedQueryRequest request, String actorRole) {
        ResourceQuerySchema schema = studentsOnly ? studentsSchema : adminUsersSchema;
        ValidatedQuery vq = validator.validateQuery(request, schema, Set.of(actorRole), settings);
        List<AuthUserDirectoryRow> authorized = loadDecryptedRows(studentsOnly);
        List<AuthUserDirectoryRow> filtered = InMemoryUnifiedQueryEvaluator.filterAndSort(
                authorized, vq, AuthDirectoryQueryService::extractField, r -> r.id().toString()
        );
        return new CountResponse(filtered.size(), vq.queryDigest(), vq.evaluatedAt());
    }

    public ExportResult export(
            boolean studentsOnly,
            ExportRequest request,
            UUID actorId,
            String actorRole
    ) {
        boolean canExportAll = EXPORT_ADMIN_ROLES.contains(actorRole);
        if (!canExportAll) {
            throw new QueryValidationException("EXPORT_FORBIDDEN", "Only authorised administrative roles may export directory accounts", Map.of("export", "Forbidden"));
        }
        ResourceQuerySchema schema = studentsOnly ? studentsSchema : adminUsersSchema;
        ValidatedExport ve = validator.validateExport(request, schema, Set.of(actorRole), settings, canExportAll);

        List<AuthUserDirectoryRow> authorized = loadDecryptedRows(studentsOnly);
        List<AuthUserDirectoryRow> exportRows;
        if (ve.scope() == ExportScope.SELECTED) {
            Set<String> selected = new HashSet<>(ve.selectedIds());
            exportRows = authorized.stream()
                    .filter(r -> selected.contains(r.id().toString()))
                    .toList();
            // Sort deterministically using validated sort rules
            exportRows = InMemoryUnifiedQueryEvaluator.filterAndSort(
                    exportRows,
                    new ValidatedQuery("", List.of(), List.of(), LogicalOperator.AND, null, 0, exportRows.size(), ve.query().sortConditions(), ve.query().queryDigest(), ve.query().evaluatedAt()),
                    AuthDirectoryQueryService::extractField, r -> r.id().toString()
            );
        } else {
            List<AuthUserDirectoryRow> filtered = InMemoryUnifiedQueryEvaluator.filterAndSort(
                    authorized, ve.query(), AuthDirectoryQueryService::extractField, r -> r.id().toString()
            );
            if (filtered.size() > settings.maxExportRows()) {
                throw new QueryValidationException("EXPORT_LIMIT_EXCEEDED", "Export exceeds row limit", Map.of("scope", "Too many rows"));
            }
            exportRows = ve.scope() == ExportScope.CURRENT_PAGE
                    ? InMemoryUnifiedQueryEvaluator.slicePage(filtered, ve.query().page(), ve.query().size())
                    : filtered;
        }

        ZoneId zoneId = ZoneId.of(settings.defaultTimezone());
        String fileName = SpreadsheetSanitizer.safeFilename(schema.resourceKey() + "_" + ve.scope().name().toLowerCase(Locale.ROOT), ve.format().extension());
        byte[] content;
        try {
            content = switch (ve.format()) {
                case CSV -> CsvExportWriter.write(ve.exportColumns(), exportRows, AuthDirectoryQueryService::extractField, zoneId);
                case XLSX -> XlsxExportWriter.write(
                        schema.title(), ve.exportColumns(), exportRows, AuthDirectoryQueryService::extractField, zoneId,
                        Map.of("Resource", schema.resourceKey(), "Scope", ve.scope().name(),
                                "Total Exported", String.valueOf(exportRows.size()),
                                "Query Digest", ve.query().queryDigest(),
                                "Evaluated At", ve.query().evaluatedAt().toString())
                );
                case PDF -> PdfExportWriter.write(
                        "IIMT University — " + schema.title(),
                        "Scope: " + ve.scope() + " | Digest: " + ve.query().queryDigest().substring(0, 16) + "...",
                        ve.exportColumns(), exportRows, AuthDirectoryQueryService::extractField, zoneId
                );
            };
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate auth export", ex);
        }

        String cols = String.join(",", ve.exportColumns().stream().map(FieldMetadata::field).toList());
        jdbc.update("""
                INSERT INTO export_audit_logs
                (id, actor_id, actor_role, resource_key, format, scope, record_count, columns_json, query_digest, outcome, details, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'SUCCESS', 'Auth directory export', ?)
                """,
                UUID.randomUUID(), actorId, actorRole, schema.resourceKey(), ve.format().name(), ve.scope().name(),
                (long) exportRows.size(), cols, ve.query().queryDigest(), Timestamp.from(Instant.now()));

        return new ExportResult(ve.format(), ve.scope(), fileName, ve.format().contentType(),
                exportRows.size(), ve.query().queryDigest(), ve.query().evaluatedAt(), content);
    }

    private List<AuthUserDirectoryRow> loadDecryptedRows(boolean studentsOnly) {
        String sql = studentsOnly
                ? "SELECT id, full_name, email, username, phone, role, active, created_at FROM users WHERE role = 'STUDENT' AND active = TRUE"
                : "SELECT id, full_name, email, username, phone, role, active, created_at FROM users";
        return jdbc.query(sql, (rs, rn) -> {
            UUID id = rs.getObject("id", UUID.class);
            String fullName = safeDecrypt(rs.getString("full_name"), id, "full_name", "");
            String email = safeDecrypt(rs.getString("email"), id, "email", "");
            Timestamp created = rs.getTimestamp("created_at");
            return new AuthUserDirectoryRow(
                    id,
                    fullName,
                    email,
                    rs.getString("username"),
                    rs.getString("phone"),
                    rs.getString("role") == null ? "STUDENT" : rs.getString("role"),
                    rs.getBoolean("active"),
                    created != null ? created.toInstant() : null
            );
        });
    }

    private String safeDecrypt(String stored, UUID userId, String column, String fallback) {
        if (stored == null || stored.isBlank()) return fallback;
        String candidate = stored;
        if (!stored.startsWith("v1:")) {
            if (stored.length() >= 28 && !stored.contains(" ") && !stored.contains("@")
                    && stored.matches("^[A-Za-z0-9+/]+=*$")) {
                candidate = "v1:" + stored;
            } else {
                return stored;
            }
        }
        try {
            return crypto.decrypt(candidate);
        } catch (RuntimeException ex) {
            log.warn("Unable to decrypt {} for user {}: {}", column, userId, ex.getMessage());
            return fallback;
        }
    }

    private static Object extractField(AuthUserDirectoryRow row, String field) {
        return switch (field) {
            case "fullName" -> row.fullName();
            case "email" -> row.email();
            case "username" -> row.username();
            case "phone" -> row.phone();
            case "role" -> row.role();
            case "active" -> row.active();
            case "createdAt" -> row.createdAt();
            default -> "";
        };
    }
}
