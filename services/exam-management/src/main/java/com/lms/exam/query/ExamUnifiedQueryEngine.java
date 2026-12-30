package com.lms.exam.query;

import com.lms.exam.application.ApiException;
import com.lms.exam.query.config.QueryFrameworkSettings;
import com.lms.exam.query.export.*;
import com.lms.exam.query.metadata.FieldMetadata;
import com.lms.exam.query.metadata.ResolvedFilterMetadataResponse;
import com.lms.exam.query.model.*;
import com.lms.exam.query.sql.JdbcUnifiedQueryBuilder;
import com.lms.exam.query.validation.QueryValidationException;
import com.lms.exam.query.validation.UnifiedQueryValidator;
import com.lms.exam.query.validation.ValidatedExport;
import com.lms.exam.query.validation.ValidatedQuery;
import com.lms.exam.service.proctoring.evidence.EvidenceStorageService;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
public class ExamUnifiedQueryEngine {

    private final JdbcTemplate jdbc;
    private final ExamQuerySchemas schemas;
    private final ExamQueryProperties properties;
    private final EvidenceStorageService storageService;
    private final UnifiedQueryValidator validator = new UnifiedQueryValidator();
    private final ExecutorService exportExecutor = Executors.newFixedThreadPool(3);

    public ExamUnifiedQueryEngine(
            JdbcTemplate jdbc,
            ExamQuerySchemas schemas,
            ExamQueryProperties properties,
            EvidenceStorageService storageService
    ) {
        this.jdbc = jdbc;
        this.schemas = schemas;
        this.properties = properties;
        this.storageService = storageService;
    }

    public ResolvedFilterMetadataResponse metadata(String resourceKey, Set<String> callerRoles, boolean canExportAllAuthorised) {
        return schemas.getRequired(resourceKey).schema().toMetadataResponse(callerRoles, properties.toSettings(), canExportAllAuthorised);
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public UnifiedQueryResponse<Map<String, Object>> query(
            String resourceKey,
            UnifiedQueryRequest request,
            Set<String> callerRoles,
            List<String> securityClauses,
            List<Object> securityParams
    ) {
        ExamQuerySchemas.ResourceDefinition def = schemas.getRequired(resourceKey);
        ValidatedQuery vq = validator.validateQuery(request, def.schema(), callerRoles, properties.toSettings());
        JdbcUnifiedQueryBuilder.BuiltSql built = JdbcUnifiedQueryBuilder.build(vq, def.columns(), securityClauses, securityParams, def.pkExpression());
        long total = countRows(def, built);
        List<Object> pageParams = new ArrayList<>(built.params());
        pageParams.add(vq.size());
        pageParams.add(vq.page() * vq.size());
        String sql = def.baseSelectSql() + " " + def.baseFromSql()
                + " WHERE " + built.whereClause()
                + (built.orderByClause().isBlank() ? "" : " ORDER BY " + built.orderByClause())
                + " LIMIT ? OFFSET ?";
        List<Map<String, Object>> rows = normalizeRows(jdbc.queryForList(sql, pageParams.toArray()));
        return UnifiedQueryResponse.of(rows, total, vq.page(), vq.size(), vq.sortConditions(), vq.queryDigest(), vq.evaluatedAt());
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CountResponse count(
            String resourceKey,
            UnifiedQueryRequest request,
            Set<String> callerRoles,
            List<String> securityClauses,
            List<Object> securityParams
    ) {
        ExamQuerySchemas.ResourceDefinition def = schemas.getRequired(resourceKey);
        ValidatedQuery vq = validator.validateQuery(request, def.schema(), callerRoles, properties.toSettings());
        JdbcUnifiedQueryBuilder.BuiltSql built = JdbcUnifiedQueryBuilder.build(vq, def.columns(), securityClauses, securityParams, def.pkExpression());
        return new CountResponse(countRows(def, built), vq.queryDigest(), vq.evaluatedAt());
    }

    public ExportOutcome executeExport(
            String resourceKey,
            ExportRequest rawRequest,
            UUID organisationId,
            UUID universityId,
            UUID actorId,
            String actorRole,
            Set<String> callerRoles,
            boolean canExportAllAuthorised,
            List<String> securityClauses,
            List<Object> securityParams
    ) {
        ExamQuerySchemas.ResourceDefinition def = schemas.getRequired(resourceKey);
        QueryFrameworkSettings settings = properties.toSettings();
        ValidatedExport ve = validator.validateExport(rawRequest, def.schema(), callerRoles, settings, canExportAllAuthorised);

        JdbcUnifiedQueryBuilder.BuiltSql built = buildExportSql(def, ve, securityClauses, securityParams);
        long totalCount = countExportRows(def, ve, built, settings);
        boolean runAsync = ve.async() || (rawRequest.async() == null && totalCount > settings.asyncExportThresholdRows());

        UUID jobId = UUID.randomUUID();
        Instant now = Instant.now();
        Instant expiresAt = now.plus(settings.exportRetentionHours(), ChronoUnit.HOURS);
        String fileName = SpreadsheetSanitizer.safeFilename(resourceKey + "_" + ve.scope().name().toLowerCase(Locale.ROOT) + "_" + now.toEpochMilli(), ve.format().extension());

        if (runAsync) {
            jdbc.update("""
                    INSERT INTO export_jobs
                    (id, university_id, organisation_id, resource_key, format, scope, status, total_records,
                     file_name, content_type, query_digest, requested_by, requested_role, created_at, expires_at)
                    VALUES (?, ?, ?, ?, ?, ?, 'PENDING', ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    jobId, universityId, organisationId, resourceKey, ve.format().name(), ve.scope().name(), totalCount,
                    fileName, ve.format().contentType(), ve.query().queryDigest(), actorId, actorRole,
                    Timestamp.from(now), Timestamp.from(expiresAt));
            ExportJobView pending = getExportJob(jobId, actorId, universityId, canExportAllAuthorised);
            CompletableFuture.runAsync(() -> runAsyncJob(def, jobId, universityId, organisationId, actorId, actorRole, ve, built, fileName, settings), exportExecutor);
            return new ExportOutcome(true, pending, null);
        }

        List<Map<String, Object>> rows = fetchExportRowsRepeatable(def, ve, built, settings);
        byte[] content = renderBytes(def.schema().title(), resourceKey, ve, rows, ZoneId.of(settings.defaultTimezone()));
        String storageKey = buildStorageKey(universityId, jobId, fileName);
        storageService.write(storageKey, content);

        jdbc.update("""
                INSERT INTO export_jobs
                (id, university_id, organisation_id, resource_key, format, scope, status, total_records,
                 file_name, content_type, size_bytes, storage_key, query_digest, requested_by, requested_role,
                 created_at, completed_at, expires_at)
                VALUES (?, ?, ?, ?, ?, ?, 'COMPLETED', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                jobId, universityId, organisationId, resourceKey, ve.format().name(), ve.scope().name(), (long) rows.size(),
                fileName, ve.format().contentType(), (long) content.length, storageKey, ve.query().queryDigest(),
                actorId, actorRole, Timestamp.from(now), Timestamp.from(Instant.now()), Timestamp.from(expiresAt));
        recordAudit(universityId, organisationId, actorId, actorRole, jobId, resourceKey, ve, rows.size(), "SUCCESS", "Synchronous export generated");
        ExportResult result = new ExportResult(ve.format(), ve.scope(), fileName, ve.format().contentType(), rows.size(), ve.query().queryDigest(), ve.query().evaluatedAt(), content);
        return new ExportOutcome(false, getExportJob(jobId, actorId, universityId, canExportAllAuthorised), result);
    }

    public ExportJobView getExportJob(UUID jobId, UUID actorId, UUID actorUniversityId, boolean isAdmin) {
        List<ExportJobView> rows = jdbc.query("""
                SELECT id, university_id, resource_key, format, scope, status, total_records,
                       file_name, content_type, size_bytes, query_digest, requested_by,
                       created_at, completed_at, expires_at, error_message
                FROM export_jobs WHERE id = ?
                """,
                (rs, rn) -> {
                    UUID jobUni = rs.getObject("university_id", UUID.class);
                    UUID requester = rs.getObject("requested_by", UUID.class);
                    if (actorUniversityId != null && jobUni != null && !actorUniversityId.equals(jobUni)) {
                        throw ApiException.forbidden("Cross-tenant export job access denied");
                    }
                    if (!isAdmin && !actorId.equals(requester)) {
                        throw ApiException.forbidden("Not authorised to access this export job");
                    }
                    UUID id = rs.getObject("id", UUID.class);
                    String status = rs.getString("status");
                    String dlUrl = "COMPLETED".equals(status) ? "/api/v1/exports/jobs/" + id + "/download" : null;
                    Timestamp comp = rs.getTimestamp("completed_at");
                    Timestamp exp = rs.getTimestamp("expires_at");
                    return new ExportJobView(
                            id, rs.getString("resource_key"), ExportFormat.valueOf(rs.getString("format")),
                            ExportScope.valueOf(rs.getString("scope")), status, rs.getLong("total_records"),
                            rs.getString("file_name"), rs.getString("content_type"),
                            rs.getObject("size_bytes") != null ? rs.getLong("size_bytes") : null,
                            rs.getString("query_digest"), String.valueOf(requester),
                            rs.getTimestamp("created_at").toInstant(),
                            comp != null ? comp.toInstant() : null,
                            exp != null ? exp.toInstant() : null,
                            dlUrl, rs.getString("error_message")
                    );
                },
                jobId
        );
        if (rows.isEmpty()) {
            throw ApiException.notFound("Export job");
        }
        return rows.getFirst();
    }

    public ExportDownloadPayload downloadExportJob(UUID jobId, UUID actorId, UUID actorUniversityId, boolean isAdmin) {
        ExportJobView job = getExportJob(jobId, actorId, actorUniversityId, isAdmin);
        if (!"COMPLETED".equals(job.status())) {
            throw ApiException.conflict("Export job is not ready (status=" + job.status() + ")");
        }
        if (job.expiresAt() != null && Instant.now().isAfter(job.expiresAt())) {
            throw ApiException.conflict("Export file expired under retention policy");
        }
        String storageKey = jdbc.queryForObject("SELECT storage_key FROM export_jobs WHERE id = ?", String.class, jobId);
        try (InputStream in = storageService.open(storageKey)) {
            return new ExportDownloadPayload(job.fileName(), job.contentType(), in.readAllBytes(), job.queryDigest(), job.totalRecords());
        } catch (IOException ex) {
            throw ApiException.conflict("Could not read export file: " + ex.getMessage());
        }
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    protected List<Map<String, Object>> fetchExportRowsRepeatable(
            ExamQuerySchemas.ResourceDefinition def, ValidatedExport ve, JdbcUnifiedQueryBuilder.BuiltSql built, QueryFrameworkSettings settings
    ) {
        return fetchExportRows(def, ve, built, settings);
    }

    private void runAsyncJob(
            ExamQuerySchemas.ResourceDefinition def, UUID jobId, UUID uniId, UUID orgId,
            UUID actorId, String actorRole, ValidatedExport ve, JdbcUnifiedQueryBuilder.BuiltSql built,
            String fileName, QueryFrameworkSettings settings
    ) {
        try {
            jdbc.update("UPDATE export_jobs SET status = 'RUNNING' WHERE id = ?", jobId);
            List<Map<String, Object>> rows = fetchExportRows(def, ve, built, settings);
            byte[] content = renderBytes(def.schema().title(), def.schema().resourceKey(), ve, rows, ZoneId.of(settings.defaultTimezone()));
            String storageKey = buildStorageKey(uniId, jobId, fileName);
            storageService.write(storageKey, content);
            jdbc.update("""
                    UPDATE export_jobs
                    SET status = 'COMPLETED', total_records = ?, size_bytes = ?, storage_key = ?, completed_at = ?
                    WHERE id = ?
                    """, (long) rows.size(), (long) content.length, storageKey, Timestamp.from(Instant.now()), jobId);
            recordAudit(uniId, orgId, actorId, actorRole, jobId, def.schema().resourceKey(), ve, rows.size(), "SUCCESS", "Asynchronous export completed");
        } catch (Exception ex) {
            jdbc.update("UPDATE export_jobs SET status = 'FAILED', completed_at = ?, error_message = ? WHERE id = ?",
                    Timestamp.from(Instant.now()), ex.getMessage(), jobId);
            recordAudit(uniId, orgId, actorId, actorRole, jobId, def.schema().resourceKey(), ve, 0, "FAILED", ex.getMessage());
        }
    }

    private JdbcUnifiedQueryBuilder.BuiltSql buildExportSql(
            ExamQuerySchemas.ResourceDefinition def, ValidatedExport ve, List<String> securityClauses, List<Object> securityParams
    ) {
        if (ve.scope() == ExportScope.SELECTED) {
            ValidatedQuery baseAuth = new ValidatedQuery("", List.of(), List.of(), LogicalOperator.AND, null,
                    0, ve.selectedIds().size(), ve.query().sortConditions(), ve.query().queryDigest(), ve.query().evaluatedAt());
            JdbcUnifiedQueryBuilder.BuiltSql base = JdbcUnifiedQueryBuilder.build(baseAuth, def.columns(), securityClauses, securityParams, def.pkExpression());
            List<UUID> uuids = new ArrayList<>();
            for (String s : ve.selectedIds()) {
                try { uuids.add(UUID.fromString(s)); }
                catch (IllegalArgumentException ex) {
                    throw new QueryValidationException("INVALID_EXPORT", "Invalid selected UUID: " + s, Map.of("selectedIds", s));
                }
            }
            List<Object> params = new ArrayList<>(base.params());
            params.addAll(uuids);
            String placeholders = String.join(", ", Collections.nCopies(uuids.size(), "?"));
            return new JdbcUnifiedQueryBuilder.BuiltSql(
                    base.whereClause() + " AND " + def.pkExpression() + " IN (" + placeholders + ")",
                    List.copyOf(params), base.orderByClause()
            );
        }
        return JdbcUnifiedQueryBuilder.build(ve.query(), def.columns(), securityClauses, securityParams, def.pkExpression());
    }

    private long countRows(ExamQuerySchemas.ResourceDefinition def, JdbcUnifiedQueryBuilder.BuiltSql built) {
        Long cnt = jdbc.queryForObject("SELECT COUNT(*) " + def.baseFromSql() + " WHERE " + built.whereClause(),
                Long.class, built.params().toArray());
        return cnt == null ? 0L : cnt;
    }

    private long countExportRows(ExamQuerySchemas.ResourceDefinition def, ValidatedExport ve, JdbcUnifiedQueryBuilder.BuiltSql built, QueryFrameworkSettings settings) {
        long total = countRows(def, built);
        if (ve.scope() == ExportScope.CURRENT_PAGE) {
            return Math.min(ve.query().size(), Math.max(0L, total - (long) ve.query().page() * ve.query().size()));
        }
        if (total > settings.maxExportRows()) {
            throw new QueryValidationException("EXPORT_LIMIT_EXCEEDED",
                    "Export matches " + total + " rows exceeding configured limit of " + settings.maxExportRows(),
                    Map.of("scope", "Too many rows"));
        }
        return total;
    }

    private List<Map<String, Object>> fetchExportRows(
            ExamQuerySchemas.ResourceDefinition def, ValidatedExport ve, JdbcUnifiedQueryBuilder.BuiltSql built, QueryFrameworkSettings settings
    ) {
        List<Object> params = new ArrayList<>(built.params());
        String limitSql;
        if (ve.scope() == ExportScope.CURRENT_PAGE) {
            limitSql = " LIMIT ? OFFSET ?";
            params.add(ve.query().size());
            params.add(ve.query().page() * ve.query().size());
        } else {
            limitSql = " LIMIT ?";
            params.add(settings.maxExportRows());
        }
        String sql = def.baseSelectSql() + " " + def.baseFromSql()
                + " WHERE " + built.whereClause()
                + (built.orderByClause().isBlank() ? "" : " ORDER BY " + built.orderByClause())
                + limitSql;
        return normalizeRows(jdbc.queryForList(sql, params.toArray()));
    }

    private byte[] renderBytes(String title, String resourceKey, ValidatedExport ve, List<Map<String, Object>> rows, ZoneId zoneId) {
        try {
            return switch (ve.format()) {
                case CSV -> CsvExportWriter.write(ve.exportColumns(), rows, (r, f) -> r.get(f), zoneId);
                case XLSX -> XlsxExportWriter.write(
                        title, ve.exportColumns(), rows, (r, f) -> r.get(f), zoneId,
                        Map.of("Resource", resourceKey, "Scope", ve.scope().name(),
                                "Total Exported", String.valueOf(rows.size()),
                                "Query Digest (SHA-256)", ve.query().queryDigest(),
                                "Evaluated At", ve.query().evaluatedAt().toString())
                );
                case PDF -> PdfExportWriter.write(
                        "IIMT University — " + title,
                        "Scope: " + ve.scope() + " | Digest: " + ve.query().queryDigest().substring(0, 16) + "...",
                        ve.exportColumns(), rows, (r, f) -> r.get(f), zoneId
                );
            };
        } catch (IOException ex) {
            throw ApiException.conflict("Failed to render export: " + ex.getMessage());
        }
    }

    private String buildStorageKey(UUID uniId, UUID jobId, String fileName) {
        String safeUni = uniId == null ? "global" : uniId.toString();
        String safeFile = fileName.replaceAll("[^A-Za-z0-9._-]", "_");
        return "exports/" + safeUni + "/" + jobId + "_" + safeFile;
    }

    private void recordAudit(UUID uniId, UUID orgId, UUID actorId, String actorRole, UUID jobId,
                             String resourceKey, ValidatedExport ve, long count, String outcome, String details) {
        String cols = String.join(",", ve.exportColumns().stream().map(FieldMetadata::field).toList());
        jdbc.update("""
                INSERT INTO export_audit_logs
                (id, university_id, organisation_id, actor_id, actor_role, job_id, resource_key, format, scope,
                 record_count, columns_json, query_digest, outcome, details, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(), uniId, orgId, actorId, actorRole, jobId, resourceKey,
                ve.format().name(), ve.scope().name(), count, cols, ve.query().queryDigest(),
                outcome, details, Timestamp.from(Instant.now()));
    }

    private List<Map<String, Object>> normalizeRows(List<Map<String, Object>> raw) {
        List<Map<String, Object>> out = new ArrayList<>(raw.size());
        for (Map<String, Object> row : raw) {
            Map<String, Object> norm = new LinkedHashMap<>();
            for (Map.Entry<String, Object> e : row.entrySet()) {
                Object v = e.getValue();
                if (v instanceof Timestamp ts) v = ts.toInstant();
                else if (v instanceof java.sql.Date d) v = d.toLocalDate();
                norm.put(e.getKey(), v);
            }
            out.add(norm);
        }
        return out;
    }

    public record ExportOutcome(boolean async, ExportJobView job, ExportResult syncResult) {}
    public record ExportDownloadPayload(String fileName, String contentType, byte[] content, String queryDigest, long totalRecords) {}
}
