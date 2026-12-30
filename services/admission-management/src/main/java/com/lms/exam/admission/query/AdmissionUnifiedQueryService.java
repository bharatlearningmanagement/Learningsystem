package com.lms.exam.admission.query;

import com.lms.exam.admission.document.AdmissionDocumentStorageService;
import com.lms.exam.admission.exception.AdmissionApiException;
import com.lms.exam.admission.security.AdmissionActor;
import com.lms.exam.admission.workflow.AdmissionWorkflowEngine;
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
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Single authoritative execution pipeline for Admission listing, counting, and CSV/XLSX/PDF export.
 * Guarantees query, count, and All-Filtered exports share identical SQL predicates and a REPEATABLE_READ snapshot.
 */
@Service
public class AdmissionUnifiedQueryService {

    public record AdmissionQueryRow(
            UUID id,
            UUID universityId,
            UUID departmentId,
            UUID programmeId,
            UUID academicSessionId,
            String applicationRef,
            String enrollmentNumber,
            String applicantName,
            String applicantEmail,
            String applicantPhone,
            int currentStep,
            String status,
            int workflowVersion,
            boolean lockedForFeePayment,
            UUID vendorId,
            UUID teamLeaderId,
            UUID consultantId,
            UUID verifiedBy,
            String rejectionReason,
            Instant submittedAt,
            Instant verifiedAt,
            long version,
            Instant createdAt,
            Instant updatedAt
    ) {}

    private static final String FROM_CLAUSE = """
            FROM admission_management.admission_application a
            LEFT JOIN admission_management.admission_applicant ap
              ON ap.application_id = a.id AND ap.university_id = a.university_id
            """;

    private static final String SELECT_COLUMNS = """
            SELECT a.id, a.university_id, a.department_id, a.programme_id, a.academic_session_id,
                   a.application_ref, a.enrollment_number, ap.full_name, ap.email, ap.phone,
                   a.current_step, a.status, a.workflow_version, a.locked_for_fee_payment,
                   a.vendor_id, a.team_leader_id, a.consultant_id, a.verified_by,
                   a.rejection_reason, a.submitted_at, a.verified_at, a.version,
                   a.created_at, a.updated_at
            """;

    private final JdbcTemplate jdbc;
    private final AdmissionQuerySchemaRegistry schemaRegistry;
    private final AdmissionQueryProperties properties;
    private final AdmissionDocumentStorageService storageService;
    private final UnifiedQueryValidator validator = new UnifiedQueryValidator();
    private final ExecutorService exportExecutor = Executors.newFixedThreadPool(2);

    public AdmissionUnifiedQueryService(
            JdbcTemplate jdbc,
            AdmissionQuerySchemaRegistry schemaRegistry,
            AdmissionQueryProperties properties,
            AdmissionDocumentStorageService storageService
    ) {
        this.jdbc = jdbc;
        this.schemaRegistry = schemaRegistry;
        this.properties = properties;
        this.storageService = storageService;
    }

    public ResolvedFilterMetadataResponse metadata(AdmissionActor actor) {
        return schemaRegistry.getSchema().toMetadataResponse(
                Set.of(actor.role()),
                properties.toSettings(),
                actor.canViewAllInUniversity()
        );
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public UnifiedQueryResponse<AdmissionQueryRow> query(
            AdmissionActor actor,
            UnifiedQueryRequest request,
            boolean pendingOnly
    ) {
        QueryFrameworkSettings settings = properties.toSettings();
        ValidatedQuery vq = validator.validateQuery(request, schemaRegistry.getSchema(), Set.of(actor.role()), settings);
        JdbcUnifiedQueryBuilder.BuiltSql built = buildAuthorisedSql(actor, vq, pendingOnly);

        long total = countByBuiltSql(built);
        List<Object> pageParams = new ArrayList<>(built.params());
        pageParams.add(vq.size());
        pageParams.add(vq.page() * vq.size());

        String sql = SELECT_COLUMNS + FROM_CLAUSE
                + " WHERE " + built.whereClause()
                + " ORDER BY " + built.orderByClause()
                + " LIMIT ? OFFSET ?";
        List<AdmissionQueryRow> rows = jdbc.query(sql, ROW_MAPPER, pageParams.toArray());

        return UnifiedQueryResponse.of(
                rows, total, vq.page(), vq.size(),
                vq.sortConditions(), vq.queryDigest(), vq.evaluatedAt()
        );
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public CountResponse count(
            AdmissionActor actor,
            UnifiedQueryRequest request,
            boolean pendingOnly
    ) {
        ValidatedQuery vq = validator.validateQuery(request, schemaRegistry.getSchema(), Set.of(actor.role()), properties.toSettings());
        JdbcUnifiedQueryBuilder.BuiltSql built = buildAuthorisedSql(actor, vq, pendingOnly);
        long total = countByBuiltSql(built);
        return new CountResponse(total, vq.queryDigest(), vq.evaluatedAt());
    }

    public ExportExecutionOutcome executeExport(
            AdmissionActor actor,
            ExportRequest rawRequest,
            boolean pendingOnly
    ) {
        QueryFrameworkSettings settings = properties.toSettings();
        ValidatedExport ve = validator.validateExport(
                rawRequest,
                schemaRegistry.getSchema(),
                Set.of(actor.role()),
                settings,
                actor.canViewAllInUniversity()
        );

        JdbcUnifiedQueryBuilder.BuiltSql built = buildExportSql(actor, ve, pendingOnly);
        long matchingCount = countExportRows(ve, built, settings);

        boolean runAsync = ve.async() || (rawRequest.async() == null && matchingCount > settings.asyncExportThresholdRows());
        UUID jobId = UUID.randomUUID();
        Instant now = Instant.now();
        Instant expiresAt = now.plus(settings.exportRetentionHours(), ChronoUnit.HOURS);
        String extFileName = SpreadsheetSanitizer.safeFilename(
                "admissions_" + ve.scope().name().toLowerCase(Locale.ROOT) + "_" + now.toEpochMilli(),
                ve.format().extension()
        );

        if (runAsync) {
            jdbc.update("""
                    INSERT INTO admission_management.export_jobs
                    (id, university_id, resource_key, format, scope, status, total_records,
                     file_name, content_type, query_digest, requested_by, requested_role, created_at, expires_at)
                    VALUES (?, ?, ?, ?, ?, 'PENDING', ?, ?, ?, ?, ?, ?, ?, ?)
                    """,
                    jobId, actor.universityId(), AdmissionQuerySchemaRegistry.RESOURCE_KEY,
                    ve.format().name(), ve.scope().name(), matchingCount,
                    extFileName, ve.format().contentType(), ve.query().queryDigest(),
                    actor.userId(), actor.role(), Timestamp.from(now), Timestamp.from(expiresAt)
            );
            ExportJobView pendingView = getExportJob(actor, jobId);
            CompletableFuture.runAsync(() -> runAsyncExportJob(jobId, actor, ve, built, extFileName, settings), exportExecutor);
            return new ExportExecutionOutcome(true, pendingView, null);
        }

        List<AdmissionQueryRow> rows = fetchExportRowsRepeatable(ve, built, settings);
        byte[] content = renderBytes(ve, rows, ZoneId.of(settings.defaultTimezone()));
        String objectKey = storageService.storeExportBytes(
                actor.universityId(), jobId, extFileName, ve.format().contentType(), content);

        jdbc.update("""
                INSERT INTO admission_management.export_jobs
                (id, university_id, resource_key, format, scope, status, total_records,
                 file_name, content_type, size_bytes, object_key, query_digest,
                 requested_by, requested_role, created_at, completed_at, expires_at)
                VALUES (?, ?, ?, ?, ?, 'COMPLETED', ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                jobId, actor.universityId(), AdmissionQuerySchemaRegistry.RESOURCE_KEY,
                ve.format().name(), ve.scope().name(), (long) rows.size(),
                extFileName, ve.format().contentType(), (long) content.length, objectKey,
                ve.query().queryDigest(), actor.userId(), actor.role(),
                Timestamp.from(now), Timestamp.from(Instant.now()), Timestamp.from(expiresAt)
        );
        recordExportAudit(actor, jobId, ve, rows.size(), "SUCCESS", "Synchronously generated export");

        ExportResult result = new ExportResult(
                ve.format(), ve.scope(), extFileName, ve.format().contentType(),
                rows.size(), ve.query().queryDigest(), ve.query().evaluatedAt(), content
        );
        return new ExportExecutionOutcome(false, getExportJob(actor, jobId), result);
    }

    public ExportJobView getExportJob(AdmissionActor actor, UUID jobId) {
        List<ExportJobView> list = jdbc.query("""
                SELECT id, university_id, resource_key, format, scope, status, total_records,
                       file_name, content_type, size_bytes, query_digest, requested_by,
                       created_at, completed_at, expires_at, error_message
                FROM admission_management.export_jobs
                WHERE id = ?
                """,
                (rs, rn) -> {
                    UUID jobUni = rs.getObject("university_id", UUID.class);
                    UUID requester = rs.getObject("requested_by", UUID.class);
                    if (!actor.isPlatformAdmin() && actor.universityId() != null && !actor.universityId().equals(jobUni)) {
                        throw AdmissionApiException.forbidden("Cross-tenant export job access denied");
                    }
                    if (!actor.canViewAllInUniversity() && !actor.userId().equals(requester)) {
                        throw AdmissionApiException.forbidden("You are not authorised to view this export job");
                    }
                    String status = rs.getString("status");
                    UUID id = rs.getObject("id", UUID.class);
                    String dlUrl = "COMPLETED".equals(status)
                            ? "/api/v1/admissions/exports/jobs/" + id + "/download"
                            : null;
                    Timestamp comp = rs.getTimestamp("completed_at");
                    Timestamp exp = rs.getTimestamp("expires_at");
                    return new ExportJobView(
                            id,
                            rs.getString("resource_key"),
                            ExportFormat.valueOf(rs.getString("format")),
                            ExportScope.valueOf(rs.getString("scope")),
                            status,
                            rs.getLong("total_records"),
                            rs.getString("file_name"),
                            rs.getString("content_type"),
                            rs.getObject("size_bytes") != null ? rs.getLong("size_bytes") : null,
                            rs.getString("query_digest"),
                            String.valueOf(requester),
                            rs.getTimestamp("created_at").toInstant(),
                            comp != null ? comp.toInstant() : null,
                            exp != null ? exp.toInstant() : null,
                            dlUrl,
                            rs.getString("error_message")
                    );
                },
                jobId
        );
        if (list.isEmpty()) {
            throw AdmissionApiException.notFound("Export job not found");
        }
        return list.get(0);
    }

    public ExportDownloadPayload downloadExportJob(AdmissionActor actor, UUID jobId) {
        ExportJobView job = getExportJob(actor, jobId);
        if (!"COMPLETED".equals(job.status())) {
            throw AdmissionApiException.conflict("Export job is not ready for download (status=" + job.status() + ")");
        }
        if (job.expiresAt() != null && Instant.now().isAfter(job.expiresAt())) {
            throw AdmissionApiException.conflict("Export file has expired under retention policy");
        }
        String objectKey = jdbc.queryForObject(
                "SELECT object_key FROM admission_management.export_jobs WHERE id = ?",
                String.class,
                jobId
        );
        byte[] content = storageService.readBytes(objectKey);
        return new ExportDownloadPayload(job.fileName(), job.contentType(), content, job.queryDigest(), job.totalRecords());
    }

    private void runAsyncExportJob(
            UUID jobId,
            AdmissionActor actor,
            ValidatedExport ve,
            JdbcUnifiedQueryBuilder.BuiltSql built,
            String fileName,
            QueryFrameworkSettings settings
    ) {
        try {
            jdbc.update("UPDATE admission_management.export_jobs SET status = 'RUNNING' WHERE id = ?", jobId);
            List<AdmissionQueryRow> rows = fetchExportRows(ve, built, settings);
            byte[] content = renderBytes(ve, rows, ZoneId.of(settings.defaultTimezone()));
            String objectKey = storageService.storeExportBytes(
                    actor.universityId(), jobId, fileName, ve.format().contentType(), content);
            jdbc.update("""
                    UPDATE admission_management.export_jobs
                    SET status = 'COMPLETED', total_records = ?, size_bytes = ?, object_key = ?, completed_at = ?
                    WHERE id = ?
                    """,
                    (long) rows.size(), (long) content.length, objectKey, Timestamp.from(Instant.now()), jobId
            );
            recordExportAudit(actor, jobId, ve, rows.size(), "SUCCESS", "Completed asynchronous export job");
        } catch (Exception ex) {
            jdbc.update("""
                    UPDATE admission_management.export_jobs
                    SET status = 'FAILED', completed_at = ?, error_message = ?
                    WHERE id = ?
                    """,
                    Timestamp.from(Instant.now()), ex.getMessage(), jobId
            );
            recordExportAudit(actor, jobId, ve, 0, "FAILED", ex.getMessage());
        }
    }

    private JdbcUnifiedQueryBuilder.BuiltSql buildAuthorisedSql(
            AdmissionActor actor,
            ValidatedQuery vq,
            boolean pendingOnly
    ) {
        List<String> securityClauses = new ArrayList<>();
        List<Object> securityParams = new ArrayList<>();

        if (!actor.isPlatformAdmin() || actor.universityId() != null) {
            if (actor.universityId() == null) {
                throw AdmissionApiException.badRequest("Active university context (X-Tenant-Id) is required");
            }
            securityClauses.add("a.university_id = ?");
            securityParams.add(actor.universityId());
        }

        if (actor.canViewAllInUniversity()) {
            if (pendingOnly) {
                if (actor.isDepartmentVerifier()) {
                    securityClauses.add("a.status = ?");
                    securityParams.add(AdmissionWorkflowEngine.FORWARDED_TO_DEPARTMENT);
                } else {
                    securityClauses.add("1 = 0");
                }
            }
        } else if (actor.isConsultant()) {
            securityClauses.add("a.consultant_id = ?");
            securityParams.add(actor.userId());
            if (pendingOnly) {
                securityClauses.add("a.status = ?");
                securityParams.add(AdmissionWorkflowEngine.FORWARDED_TO_CONSULTANT);
            }
        } else if (actor.isTeamLeader()) {
            securityClauses.add("a.team_leader_id = ?");
            securityParams.add(actor.userId());
            if (pendingOnly) {
                securityClauses.add("a.status = ?");
                securityParams.add(AdmissionWorkflowEngine.SUBMITTED_TO_TL);
            }
        } else if (actor.isVendor()) {
            securityClauses.add("a.vendor_id = ?");
            securityParams.add(actor.userId());
            if (pendingOnly) {
                securityClauses.add("a.status = ?");
                securityParams.add(AdmissionWorkflowEngine.CORRECTION_REQUESTED);
            }
        } else {
            throw AdmissionApiException.forbidden("Not authorised to query admission applications");
        }

        return JdbcUnifiedQueryBuilder.build(
                vq, schemaRegistry.getColumnMappings(), securityClauses, securityParams, "a.id"
        );
    }

    private JdbcUnifiedQueryBuilder.BuiltSql buildExportSql(
            AdmissionActor actor,
            ValidatedExport ve,
            boolean pendingOnly
    ) {
        if (ve.scope() == ExportScope.SELECTED) {
            // Build base security predicate + IN (selectedIds) while ignoring optional text filters so selected rows stay strictly authorized
            ValidatedQuery baseAuthOnly = new ValidatedQuery(
                    "", List.of(), List.of(), LogicalOperator.AND, null,
                    0, ve.selectedIds().size(), ve.query().sortConditions(),
                    ve.query().queryDigest(), ve.query().evaluatedAt()
            );
            JdbcUnifiedQueryBuilder.BuiltSql base = buildAuthorisedSql(actor, baseAuthOnly, pendingOnly);
            List<UUID> uuids = new ArrayList<>(ve.selectedIds().size());
            for (String s : ve.selectedIds()) {
                try {
                    uuids.add(UUID.fromString(s));
                } catch (IllegalArgumentException ex) {
                    throw new QueryValidationException("INVALID_EXPORT", "Invalid selected ID UUID: " + s, Map.of("selectedIds", s));
                }
            }
            List<Object> params = new ArrayList<>(base.params());
            String placeholders = String.join(", ", Collections.nCopies(uuids.size(), "?"));
            params.addAll(uuids);
            String where = base.whereClause() + " AND a.id IN (" + placeholders + ")";
            return new JdbcUnifiedQueryBuilder.BuiltSql(where, List.copyOf(params), base.orderByClause());
        }
        return buildAuthorisedSql(actor, ve.query(), pendingOnly);
    }

    private long countByBuiltSql(JdbcUnifiedQueryBuilder.BuiltSql built) {
        Long cnt = jdbc.queryForObject(
                "SELECT COUNT(*) " + FROM_CLAUSE + " WHERE " + built.whereClause(),
                Long.class,
                built.params().toArray()
        );
        return cnt == null ? 0L : cnt;
    }

    private long countExportRows(ValidatedExport ve, JdbcUnifiedQueryBuilder.BuiltSql built, QueryFrameworkSettings settings) {
        if (ve.scope() == ExportScope.CURRENT_PAGE) {
            long total = countByBuiltSql(built);
            long remaining = Math.max(0L, total - (long) ve.query().page() * ve.query().size());
            return Math.min(ve.query().size(), remaining);
        }
        long total = countByBuiltSql(built);
        if (total > settings.maxExportRows()) {
            throw new QueryValidationException("EXPORT_LIMIT_EXCEEDED",
                    "Filtered export matches " + total + " rows which exceeds limit of " + settings.maxExportRows(),
                    Map.of("scope", "Too many rows"));
        }
        return total;
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    protected List<AdmissionQueryRow> fetchExportRowsRepeatable(
            ValidatedExport ve,
            JdbcUnifiedQueryBuilder.BuiltSql built,
            QueryFrameworkSettings settings
    ) {
        return fetchExportRows(ve, built, settings);
    }

    private List<AdmissionQueryRow> fetchExportRows(
            ValidatedExport ve,
            JdbcUnifiedQueryBuilder.BuiltSql built,
            QueryFrameworkSettings settings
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
        String sql = SELECT_COLUMNS + FROM_CLAUSE
                + " WHERE " + built.whereClause()
                + " ORDER BY " + built.orderByClause()
                + limitSql;
        return jdbc.query(sql, ROW_MAPPER, params.toArray());
    }

    private byte[] renderBytes(ValidatedExport ve, List<AdmissionQueryRow> rows, ZoneId zoneId) {
        try {
            return switch (ve.format()) {
                case CSV -> CsvExportWriter.write(ve.exportColumns(), rows, AdmissionUnifiedQueryService::extractFieldValue, zoneId);
                case XLSX -> XlsxExportWriter.write(
                        "Admissions", ve.exportColumns(), rows, AdmissionUnifiedQueryService::extractFieldValue, zoneId,
                        Map.of(
                                "Resource", AdmissionQuerySchemaRegistry.RESOURCE_KEY,
                                "Scope", ve.scope().name(),
                                "Total Exported", String.valueOf(rows.size()),
                                "Query Digest (SHA-256)", ve.query().queryDigest(),
                                "Evaluated At", ve.query().evaluatedAt().toString()
                        )
                );
                case PDF -> PdfExportWriter.write(
                        "IIMT University — Admissions Report",
                        "Scope: " + ve.scope() + " | Digest: " + ve.query().queryDigest().substring(0, 16) + "...",
                        ve.exportColumns(), rows, AdmissionUnifiedQueryService::extractFieldValue, zoneId
                );
            };
        } catch (IOException ex) {
            throw AdmissionApiException.conflict("Failed to generate " + ve.format() + " export: " + ex.getMessage());
        }
    }

    private void recordExportAudit(
            AdmissionActor actor, UUID jobId, ValidatedExport ve, long recordCount, String outcome, String details
    ) {
        String cols = String.join(",", ve.exportColumns().stream().map(FieldMetadata::field).toList());
        jdbc.update("""
                INSERT INTO admission_management.export_audit_logs
                (id, university_id, actor_id, actor_role, job_id, resource_key, format, scope,
                 record_count, columns_json, query_digest, outcome, details, occurred_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                UUID.randomUUID(), actor.universityId(), actor.userId(), actor.role(), jobId,
                AdmissionQuerySchemaRegistry.RESOURCE_KEY, ve.format().name(), ve.scope().name(),
                recordCount, cols, ve.query().queryDigest(), outcome, details, Timestamp.from(Instant.now())
        );
    }

    public static Object extractFieldValue(AdmissionQueryRow r, String field) {
        return switch (field) {
            case "applicationRef" -> r.applicationRef();
            case "enrollmentNumber" -> r.enrollmentNumber();
            case "applicantName" -> r.applicantName();
            case "applicantEmail" -> r.applicantEmail();
            case "applicantPhone" -> r.applicantPhone();
            case "universityId" -> r.universityId();
            case "departmentId" -> r.departmentId();
            case "programmeId" -> r.programmeId();
            case "academicSessionId" -> r.academicSessionId();
            case "currentStep" -> r.currentStep();
            case "status" -> r.status();
            case "lockedForFeePayment" -> r.lockedForFeePayment();
            case "vendorId" -> r.vendorId();
            case "teamLeaderId" -> r.teamLeaderId();
            case "consultantId" -> r.consultantId();
            case "verifiedBy" -> r.verifiedBy();
            case "rejectionReason" -> r.rejectionReason();
            case "submittedAt" -> r.submittedAt();
            case "verifiedAt" -> r.verifiedAt();
            case "createdAt" -> r.createdAt();
            case "updatedAt" -> r.updatedAt();
            default -> "";
        };
    }

    private static final RowMapper<AdmissionQueryRow> ROW_MAPPER = (rs, rn) -> {
        Timestamp sub = rs.getTimestamp("submitted_at");
        Timestamp ver = rs.getTimestamp("verified_at");
        Timestamp cre = rs.getTimestamp("created_at");
        Timestamp upd = rs.getTimestamp("updated_at");
        return new AdmissionQueryRow(
                rs.getObject("id", UUID.class),
                rs.getObject("university_id", UUID.class),
                rs.getObject("department_id", UUID.class),
                rs.getObject("programme_id", UUID.class),
                rs.getObject("academic_session_id", UUID.class),
                rs.getString("application_ref"),
                rs.getString("enrollment_number"),
                rs.getString("full_name"),
                rs.getString("email"),
                rs.getString("phone"),
                rs.getInt("current_step"),
                rs.getString("status"),
                rs.getInt("workflow_version"),
                rs.getBoolean("locked_for_fee_payment"),
                rs.getObject("vendor_id", UUID.class),
                rs.getObject("team_leader_id", UUID.class),
                rs.getObject("consultant_id", UUID.class),
                rs.getObject("verified_by", UUID.class),
                rs.getString("rejection_reason"),
                sub != null ? sub.toInstant() : null,
                ver != null ? ver.toInstant() : null,
                rs.getLong("version"),
                cre != null ? cre.toInstant() : null,
                upd != null ? upd.toInstant() : null
        );
    };

    public record ExportExecutionOutcome(boolean async, ExportJobView job, ExportResult syncResult) {}
    public record ExportDownloadPayload(String fileName, String contentType, byte[] content, String queryDigest, long totalRecords) {}
}
