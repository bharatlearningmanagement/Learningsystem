package com.lms.exam.admission.controller;

import com.lms.exam.admission.dto.AdmissionDtos.*;
import com.lms.exam.admission.query.AdmissionUnifiedQueryService;
import com.lms.exam.admission.security.AdmissionActor;
import com.lms.exam.admission.service.AdmissionService;
import com.lms.exam.query.metadata.ResolvedFilterMetadataResponse;
import com.lms.exam.query.model.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/admissions")
@Tag(name = "Admission Management (Steps 1-7)")
public class AdmissionController {

    private final AdmissionService service;
    private final AdmissionUnifiedQueryService queryService;

    public AdmissionController(AdmissionService service, AdmissionUnifiedQueryService queryService) {
        this.service = service;
        this.queryService = queryService;
    }

    @GetMapping("/metadata")
    @Operation(summary = "Return role-authorised filter & export metadata for Admission Applications")
    public ResolvedFilterMetadataResponse metadata(
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return queryService.metadata(AdmissionActor.from(auth, tenantId));
    }

    @PostMapping("/query")
    @Operation(summary = "Execute Unified Search + Field Filters + Date Range + Sort + Pagination query")
    public UnifiedQueryResponse<AdmissionUnifiedQueryService.AdmissionQueryRow> unifiedQuery(
            @RequestBody(required = false) UnifiedQueryRequest request,
            @RequestParam(defaultValue = "false") boolean pendingOnly,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return queryService.query(AdmissionActor.from(auth, tenantId), request, pendingOnly);
    }

    @PostMapping("/count")
    @Operation(summary = "Count records matching Unified Query conditions")
    public CountResponse unifiedCount(
            @RequestBody(required = false) UnifiedQueryRequest request,
            @RequestParam(defaultValue = "false") boolean pendingOnly,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return queryService.count(AdmissionActor.from(auth, tenantId), request, pendingOnly);
    }

    @PostMapping("/exports")
    @Operation(summary = "Export filtered, current-page, selected, or authorised admissions as CSV/XLSX/PDF")
    public ResponseEntity<?> unifiedExport(
            @RequestBody ExportRequest request,
            @RequestParam(defaultValue = "false") boolean pendingOnly,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        var outcome = queryService.executeExport(AdmissionActor.from(auth, tenantId), request, pendingOnly);
        if (outcome.async()) {
            return ResponseEntity.accepted().body(outcome.job());
        }
        var res = outcome.syncResult();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + res.fileName().replace("\"", "_") + "\"")
                .header(HttpHeaders.CONTENT_TYPE, res.contentType())
                .header("X-Export-Query-Digest", res.queryDigest())
                .header("X-Export-Record-Count", String.valueOf(res.recordCount()))
                .body(res.content());
    }

    @GetMapping("/exports/jobs/{jobId}")
    @Operation(summary = "Inspect export job status and download availability")
    public ExportJobView exportJobStatus(
            @PathVariable UUID jobId,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return queryService.getExportJob(AdmissionActor.from(auth, tenantId), jobId);
    }

    @GetMapping("/exports/jobs/{jobId}/download")
    @Operation(summary = "Download completed export job artifact")
    public ResponseEntity<byte[]> downloadExportJob(
            @PathVariable UUID jobId,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        var payload = queryService.downloadExportJob(AdmissionActor.from(auth, tenantId), jobId);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + payload.fileName().replace("\"", "_") + "\"")
                .header(HttpHeaders.CONTENT_TYPE, payload.contentType())
                .header("X-Export-Query-Digest", payload.queryDigest())
                .header("X-Export-Record-Count", String.valueOf(payload.totalRecords()))
                .body(payload.content());
    }

    @GetMapping("/dashboard")
    @Operation(summary = "Return tenant-scoped admission dashboard counts")
    public DashboardSummaryResponse dashboard(
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.dashboardSummary(AdmissionActor.from(auth, tenantId));
    }

    @GetMapping
    @Operation(summary = "List admission applications scoped by PDF user hierarchy")
    public List<ApplicationSummaryResponse> list(
            @RequestParam(required = false) String status,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listApplications(AdmissionActor.from(auth, tenantId), status);
    }

    @PostMapping
    @Operation(summary = "Step 1: Create a new student admission application (DRAFT)")
    public ResponseEntity<ApplicationDetailResponse> create(
            @Valid @RequestBody CreateApplicationRequest request,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId,
            @RequestHeader(value = "Authorization", required = false) String bearer,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        ApplicationDetailResponse created = service.createApplication(
                AdmissionActor.from(auth, tenantId), request, bearer, correlationId);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get admission application details, documents, and approval history")
    public ApplicationDetailResponse get(
            @PathVariable UUID id,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.getDetail(AdmissionActor.from(auth, tenantId), id);
    }

    @PatchMapping("/{id}")
    @Operation(summary = "Step 2: Fill or update student details (DRAFT or CORRECTION_REQUESTED)")
    public ApplicationDetailResponse updateDetails(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateDetailsRequest request,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return service.updateDetails(AdmissionActor.from(auth, tenantId), id, request, correlationId);
    }

    @PostMapping(value = "/{id}/documents/upload", consumes = org.springframework.http.MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(summary = "Step 3/6: Upload real document binary (PDF/JPG/PNG) with tenant isolation and DB rollback")
    public ResponseEntity<DocumentResponse> uploadDocumentMultipart(
            @PathVariable UUID id,
            @RequestParam("documentType") String documentType,
            @RequestParam("file") org.springframework.web.multipart.MultipartFile file,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) throws java.io.IOException {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.uploadDocumentMultipart(
                        AdmissionActor.from(auth, tenantId), id, documentType,
                        file.getOriginalFilename(), file.getContentType(), file.getBytes(), correlationId));
    }

    @GetMapping("/{id}/documents/{docId}/download")
    @Operation(summary = "Download stored document binary with strict tenant and hierarchy authorization")
    public ResponseEntity<byte[]> downloadDocument(
            @PathVariable UUID id,
            @PathVariable UUID docId,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        var payload = service.downloadDocument(AdmissionActor.from(auth, tenantId), id, docId);
        return ResponseEntity.ok()
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + payload.fileName().replace("\"", "_") + "\"")
                .header(org.springframework.http.HttpHeaders.CONTENT_TYPE, payload.contentType())
                .body(payload.content());
    }

    @PostMapping("/{id}/documents/{docId}/verify")
    @Operation(summary = "Verify or unverify an admission document (self-verification prohibited)")
    public DocumentResponse verifyDocument(
            @PathVariable UUID id,
            @PathVariable UUID docId,
            @RequestBody(required = false) Map<String, Boolean> body,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        boolean verified = body == null || Boolean.TRUE.equals(body.getOrDefault("verified", true));
        return service.verifyDocument(AdmissionActor.from(auth, tenantId), id, docId, verified, correlationId);
    }

    @DeleteMapping("/{id}/documents/{docId}")
    @Operation(summary = "Delete an unverified document while application is editable")
    public ResponseEntity<Void> deleteDocument(
            @PathVariable UUID id,
            @PathVariable UUID docId,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        service.deleteDocument(AdmissionActor.from(auth, tenantId), id, docId, correlationId);
        return ResponseEntity.noContent().build();
    }

    @PostMapping("/{id}/documents")
    @Operation(summary = "Step 3: Upload admission document metadata (MinIO object reference)")
    public ResponseEntity<DocumentResponse> uploadDocument(
            @PathVariable UUID id,
            @Valid @RequestBody UploadDocumentRequest request,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.uploadDocument(AdmissionActor.from(auth, tenantId), id, request, correlationId));
    }

    @PostMapping("/{id}/submit")
    @Operation(summary = "Step 4: Submit application to Team Leader for review")
    public ApplicationDetailResponse submit(
            @PathVariable UUID id,
            @RequestBody Map<String, Long> body,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        long version = body.getOrDefault("version", 0L);
        return service.submitApplication(AdmissionActor.from(auth, tenantId), id, version, correlationId);
    }

    @PostMapping("/{id}/team-leader-review")
    @Operation(summary = "Step 5: Team Leader review (CORRECTION or FORWARD_TO_CONSULTANT)")
    public ApplicationDetailResponse teamLeaderReview(
            @PathVariable UUID id,
            @Valid @RequestBody ReviewDecisionRequest request,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return service.teamLeaderReview(AdmissionActor.from(auth, tenantId), id, request, correlationId);
    }

    @PostMapping("/{id}/consultant-review")
    @Operation(summary = "Step 6: Consultant review (CORRECTION or FORWARD_TO_DEPARTMENT)")
    public ApplicationDetailResponse consultantReview(
            @PathVariable UUID id,
            @Valid @RequestBody ReviewDecisionRequest request,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return service.consultantReview(AdmissionActor.from(auth, tenantId), id, request, correlationId);
    }

    @PostMapping("/{id}/department-verification")
    @Operation(summary = "Step 7: Department Verification — APPROVE (assign Enrollment No. & lock for fee) or REJECT")
    public ApplicationDetailResponse departmentVerification(
            @PathVariable UUID id,
            @Valid @RequestBody ReviewDecisionRequest request,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId,
            @RequestHeader(value = "X-Correlation-Id", required = false) String correlationId) {
        return service.departmentVerify(AdmissionActor.from(auth, tenantId), id, request, correlationId);
    }

    @GetMapping("/{id}/history")
    @Operation(summary = "Retrieve immutable approval history for an admission application")
    public List<ApprovalHistoryResponse> history(
            @PathVariable UUID id,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.getHistory(AdmissionActor.from(auth, tenantId), id);
    }

    @GetMapping("/{id}/workflow")
    @Operation(summary = "Return current workflow state, version, and permitted next actions for the caller")
    public WorkflowStatusResponse workflow(
            @PathVariable UUID id,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.getWorkflowStatus(AdmissionActor.from(auth, tenantId), id);
    }

    @GetMapping("/verifications/pending")
    @Operation(summary = "List applications awaiting action by the caller's role in the PDF hierarchy")
    public List<ApplicationSummaryResponse> pendingVerifications(
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listPendingVerifications(AdmissionActor.from(auth, tenantId));
    }

    @GetMapping("/{id}/audit")
    @Operation(summary = "Retrieve tenant-isolated audit trail for an admission application")
    public List<AuditEventResponse> audit(
            @PathVariable UUID id,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.getAuditEvents(AdmissionActor.from(auth, tenantId), id);
    }

    @GetMapping("/{id}/documents/{docId}/download-url")
    @Operation(summary = "Return a short-lived tenant-scoped download reference for an admission document")
    public Map<String, Object> documentDownloadUrl(
            @PathVariable UUID id,
            @PathVariable UUID docId,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.getDocumentDownloadReference(AdmissionActor.from(auth, tenantId), id, docId);
    }

    @GetMapping("/page")
    @Operation(summary = "List admission applications with server-side pagination and status filter")
    public Map<String, Object> listPaged(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listApplicationsPaged(AdmissionActor.from(auth, tenantId), status, page, size);
    }
}
