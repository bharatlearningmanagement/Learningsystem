package com.lms.exam.role.approval;

import com.lms.exam.query.metadata.ResolvedFilterMetadataResponse;
import com.lms.exam.query.model.*;
import com.lms.exam.role.exception.ApiException;
import com.lms.exam.role.query.RoleQuerySchemas;
import com.lms.exam.role.query.RoleSecurityQueryHelper;
import com.lms.exam.role.query.RoleUnifiedQueryEngine;
import com.lms.exam.role.security.ActorContext;
import com.lms.exam.role.security.TenantContextHolder;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@RestController
@RequestMapping({"/api/v1/approvals", "/api/v1/academic/approvals", "/api/v1/role-management/approvals"})
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'UNIVERSITY_ADMIN', 'DEPARTMENT_ADMIN', 'DEPARTMENT', 'FACULTY', 'EXAM_CONTROLLER', 'EXAMINER', 'EVALUATOR', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN')")
public class ApprovalWorkflowController {
    private final JdbcTemplate jdbc;
    private final ActorContext actor;
    private final boolean rejectionReasonRequired;
    private final RoleUnifiedQueryEngine queryEngine;

    public ApprovalWorkflowController(
            JdbcTemplate jdbc,
            ActorContext actor,
            @Value("${app.approval.rejection-reason-required}") boolean rejectionReasonRequired,
            RoleUnifiedQueryEngine queryEngine) {
        this.jdbc = jdbc;
        this.actor = actor;
        this.rejectionReasonRequired = rejectionReasonRequired;
        this.queryEngine = queryEngine;
    }

    @GetMapping("/metadata")
    public ResolvedFilterMetadataResponse metadata(JwtAuthenticationToken auth) {
        var roles = RoleSecurityQueryHelper.callerRoles(auth);
        return queryEngine.metadata(RoleQuerySchemas.RES_APPROVALS, roles, RoleSecurityQueryHelper.canExportAllAuthorised(roles));
    }

    @PostMapping("/query")
    public UnifiedQueryResponse<java.util.Map<String, Object>> unifiedQuery(
            @RequestBody(required = false) UnifiedQueryRequest request, JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        return queryEngine.query(RoleQuerySchemas.RES_APPROVALS, request, RoleSecurityQueryHelper.callerRoles(auth),
                List.of("w.organisation_id = ?"), List.of(orgId));
    }

    @PostMapping("/count")
    public CountResponse unifiedCount(
            @RequestBody(required = false) UnifiedQueryRequest request, JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        return queryEngine.count(RoleQuerySchemas.RES_APPROVALS, request, RoleSecurityQueryHelper.callerRoles(auth),
                List.of("w.organisation_id = ?"), List.of(orgId));
    }

    @PostMapping("/exports")
    public ResponseEntity<?> unifiedExport(@RequestBody ExportRequest request, JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        UUID uniId = TenantContextHolder.currentUniversityId();
        var roles = RoleSecurityQueryHelper.callerRoles(auth);
        var outcome = queryEngine.executeExport(
                RoleQuerySchemas.RES_APPROVALS, request, orgId, uniId,
                actor.userId(auth), RoleSecurityQueryHelper.primaryRole(auth), roles,
                RoleSecurityQueryHelper.canExportAllAuthorised(roles),
                List.of("w.organisation_id = ?"), List.of(orgId), "/api/v1/approvals/exports/jobs"
        );
        return RoleSecurityQueryHelper.toExportResponse(outcome);
    }

    @GetMapping("/exports/jobs/{jobId}")
    public ExportJobView exportJob(@PathVariable UUID jobId, JwtAuthenticationToken auth) {
        return queryEngine.getExportJob(jobId, actor.userId(auth), TenantContextHolder.currentUniversityId(),
                RoleSecurityQueryHelper.canExportAllAuthorised(RoleSecurityQueryHelper.callerRoles(auth)), "/api/v1/approvals/exports/jobs");
    }

    @GetMapping("/exports/jobs/{jobId}/download")
    public ResponseEntity<byte[]> downloadExportJob(@PathVariable UUID jobId, JwtAuthenticationToken auth) {
        return RoleSecurityQueryHelper.toDownloadResponse(queryEngine.downloadJob(jobId, actor.userId(auth), TenantContextHolder.currentUniversityId(),
                RoleSecurityQueryHelper.canExportAllAuthorised(RoleSecurityQueryHelper.callerRoles(auth)), "/api/v1/approvals/exports/jobs"));
    }

    public record SubmitWorkflowRequest(
            @NotBlank String entityType,
            @NotNull UUID entityId,
            @Size(max = 2000) String remarks) {}

    public record TransitionWorkflowRequest(
            @NotNull @Min(0) Long version,
            @NotBlank String action,
            @Size(max = 2000) String remarks) {}

    public record WorkflowResponse(
            UUID id,
            String entityType,
            UUID entityId,
            String currentStage,
            String status,
            UUID submittedBy,
            Instant submittedAt,
            UUID decidedBy,
            Instant decidedAt,
            long version) {}

    public record HistoryResponse(
            UUID id,
            UUID workflowId,
            String fromStage,
            String toStage,
            String action,
            UUID actorId,
            String actorRole,
            String remarks,
            Instant occurredAt) {}

    @PostMapping
    @Transactional
    public ResponseEntity<WorkflowResponse> submit(
            @Valid @RequestBody SubmitWorkflowRequest req,
            JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        UUID userId = actor.userId(auth);
        UUID id = UUID.randomUUID();
        String entityType = req.entityType().trim().toUpperCase(Locale.ROOT);
        try {
            jdbc.update("""
                    INSERT INTO approval_workflows (
                        id, organisation_id, entity_type, entity_id, current_stage, status, submitted_by
                    ) VALUES (?, ?, ?, ?, 'DEPARTMENT_REVIEW', 'PENDING', ?)
                    """, id, orgId, entityType, req.entityId(), userId);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("An active approval workflow already exists for this entity");
        }
        recordHistory(orgId, id, "FACULTY_DRAFT", "DEPARTMENT_REVIEW", "SUBMITTED",
                userId, extractRole(auth), req.remarks());
        return ResponseEntity.status(HttpStatus.CREATED).body(get(orgId, id));
    }

    @PostMapping("/{workflowId}/transition")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'UNIVERSITY_ADMIN', 'DEPARTMENT_ADMIN', 'DEPARTMENT', 'EXAM_CONTROLLER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN')")
    @Transactional
    public WorkflowResponse transition(
            @PathVariable UUID workflowId,
            @Valid @RequestBody TransitionWorkflowRequest req,
            JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        UUID userId = actor.userId(auth);
        WorkflowResponse current = lock(orgId, workflowId, req.version());
        String action = req.action().trim().toUpperCase(Locale.ROOT);

        if ("APPROVED".equals(current.status()) || "REJECTED".equals(current.status())
                || "CANCELLED".equals(current.status()) || "WITHDRAWN".equals(current.status())) {
            throw ApiException.conflict("Approval workflow is already completed with status " + current.status());
        }
        if (("APPROVED".equals(action) || "PUBLISHED".equals(action))
                && userId.equals(current.submittedBy())) {
            throw ApiException.forbidden(
                    "Self-approval is prohibited. An independent authorised authority must approve this record.");
        }

        String nextStage;
        String nextStatus;
        switch (action) {
            case "REVIEWED" -> {
                nextStage = switch (current.currentStage()) {
                    case "DEPARTMENT_REVIEW" -> "EXAM_CONTROLLER_REVIEW";
                    case "EXAM_CONTROLLER_REVIEW" -> "UNIVERSITY_ADMIN_APPROVAL";
                    default -> throw ApiException.conflict("Cannot advance review from stage " + current.currentStage());
                };
                nextStatus = "IN_REVIEW";
            }
            case "APPROVED", "PUBLISHED" -> {
                nextStage = "PUBLISHED";
                nextStatus = "APPROVED";
            }
            case "REJECTED" -> {
                if (rejectionReasonRequired && (req.remarks() == null || req.remarks().isBlank())) {
                    throw ApiException.badRequest("Remarks are required when rejecting");
                }
                nextStage = "RETURNED";
                nextStatus = "REJECTED";
            }
            case "RETURNED" -> {
                nextStage = "RETURNED";
                nextStatus = "RETURNED";
            }
            default -> throw ApiException.badRequest("Unsupported workflow action: " + action);
        }

        boolean terminal = "APPROVED".equals(nextStatus) || "REJECTED".equals(nextStatus);
        jdbc.update("""
                UPDATE approval_workflows SET
                    current_stage = ?, status = ?,
                    decided_by = CASE WHEN ? THEN ? ELSE decided_by END,
                    decided_at = CASE WHEN ? THEN CURRENT_TIMESTAMP ELSE decided_at END,
                    version = version + 1
                WHERE organisation_id = ? AND id = ?
                """, nextStage, nextStatus, terminal, userId, terminal, orgId, workflowId);
        recordHistory(orgId, workflowId, current.currentStage(), nextStage, action,
                userId, extractRole(auth), req.remarks());
        return get(orgId, workflowId);
    }

    @GetMapping
    public List<WorkflowResponse> list(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String status,
            JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        return jdbc.query("""
                SELECT * FROM approval_workflows
                WHERE organisation_id = ?
                  AND (CAST(? AS VARCHAR) IS NULL OR entity_type = ?)
                  AND (CAST(? AS VARCHAR) IS NULL OR status = ?)
                ORDER BY submitted_at DESC
                LIMIT 100
                """, (rs, row) -> map(rs), orgId, entityType, entityType, status, status);
    }

    @GetMapping("/{workflowId}/history")
    public List<HistoryResponse> history(@PathVariable UUID workflowId, JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        get(orgId, workflowId);
        return jdbc.query("""
                SELECT * FROM approval_history
                WHERE organisation_id = ? AND workflow_id = ?
                ORDER BY occurred_at DESC, id DESC
                """, (rs, row) -> new HistoryResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("workflow_id", UUID.class),
                rs.getString("from_stage"),
                rs.getString("to_stage"),
                rs.getString("action"),
                rs.getObject("actor_id", UUID.class),
                rs.getString("actor_role"),
                rs.getString("remarks"),
                toInstant(rs.getTimestamp("occurred_at"))), orgId, workflowId);
    }

    private WorkflowResponse get(UUID orgId, UUID id) {
        List<WorkflowResponse> rows = jdbc.query(
                "SELECT * FROM approval_workflows WHERE organisation_id = ? AND id = ?",
                (rs, row) -> map(rs), orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Approval workflow");
        return rows.getFirst();
    }

    private WorkflowResponse lock(UUID orgId, UUID id, long version) {
        List<WorkflowResponse> rows = jdbc.query(
                "SELECT * FROM approval_workflows WHERE organisation_id = ? AND id = ? FOR UPDATE",
                (rs, row) -> map(rs), orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Approval workflow");
        if (rows.getFirst().version() != version) {
            throw ApiException.conflict("Approval workflow has changed; reload and try again");
        }
        return rows.getFirst();
    }

    private void recordHistory(UUID orgId, UUID workflowId, String fromStage, String toStage,
                               String action, UUID actorId, String actorRole, String remarks) {
        jdbc.update("""
                INSERT INTO approval_history (
                    id, organisation_id, workflow_id, from_stage, to_stage, action, actor_id, actor_role, remarks
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), orgId, workflowId, fromStage, toStage, action, actorId, actorRole,
                remarks == null || remarks.isBlank() ? null : remarks.trim());
    }

    private WorkflowResponse map(ResultSet rs) throws SQLException {
        return new WorkflowResponse(
                rs.getObject("id", UUID.class),
                rs.getString("entity_type"),
                rs.getObject("entity_id", UUID.class),
                rs.getString("current_stage"),
                rs.getString("status"),
                rs.getObject("submitted_by", UUID.class),
                toInstant(rs.getTimestamp("submitted_at")),
                rs.getObject("decided_by", UUID.class),
                toInstant(rs.getTimestamp("decided_at")),
                rs.getLong("version"));
    }

    private static String extractRole(JwtAuthenticationToken auth) {
        String role = auth.getToken().getClaimAsString("role");
        return role != null ? role : "USER";
    }

    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
