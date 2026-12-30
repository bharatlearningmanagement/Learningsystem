package com.lms.exam.lms.controller;

import com.lms.exam.lms.dto.LmsDtos.*;
import com.lms.exam.lms.entity.LmsApprovalHistory;
import com.lms.exam.lms.entity.SlmDispatch;
import com.lms.exam.lms.entity.SlmMaterial;
import com.lms.exam.lms.security.LmsActor;
import com.lms.exam.lms.service.LmsSlmService;
import com.lms.exam.lms.service.LmsSlmService.StoredBinary;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/lms/slm")
public class LmsSlmController {
    private final LmsSlmService service;

    public LmsSlmController(LmsSlmService service) {
        this.service = service;
    }

    @GetMapping("/me")
    public List<SlmMaterial> listForStudent(
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listForStudent(LmsActor.from(auth, tenantId));
    }

    @GetMapping
    public Page<SlmMaterial> listForStaff(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listForStaff(LmsActor.from(auth, tenantId), status, PaginationUtils.page(page, size));
    }

    @PostMapping
    public ResponseEntity<SlmMaterial> create(
            @Valid @RequestBody CreateSlmRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(LmsActor.from(auth, tenantId), req));
    }

    @PutMapping("/{id}")
    public SlmMaterial update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateSlmRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.update(LmsActor.from(auth, tenantId), id, req);
    }

    @PostMapping(value = "/{id}/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public SlmMaterial upload(
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.uploadFile(LmsActor.from(auth, tenantId), id, file);
    }

    @PostMapping("/{id}/submit")
    public SlmMaterial submit(
            @PathVariable UUID id,
            @RequestParam(required = false) String remarks,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.submitForApproval(LmsActor.from(auth, tenantId), id, remarks);
    }

    @PostMapping("/{id}/review")
    public SlmMaterial review(
            @PathVariable UUID id,
            @Valid @RequestBody SlmReviewRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.review(LmsActor.from(auth, tenantId), id, req);
    }

    @GetMapping("/{id}/history")
    public List<LmsApprovalHistory> history(
            @PathVariable UUID id,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.approvalHistory(LmsActor.from(auth, tenantId), id);
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<byte[]> download(
            @PathVariable UUID id,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        StoredBinary bin = service.downloadFile(LmsActor.from(auth, tenantId), id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(bin.contentType() == null ? "application/octet-stream" : bin.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(bin.fileName()).build().toString())
                .body(bin.bytes());
    }

    @GetMapping("/dispatches/me")
    public List<SlmDispatch> myDispatches(
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listDispatchesForStudent(LmsActor.from(auth, tenantId));
    }

    @GetMapping("/dispatches")
    public Page<SlmDispatch> listDispatches(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listDispatchesForStaff(LmsActor.from(auth, tenantId), PaginationUtils.page(page, size));
    }

    @PostMapping("/dispatches")
    public ResponseEntity<SlmDispatch> createDispatch(
            @Valid @RequestBody CreateSlmDispatchRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createDispatch(LmsActor.from(auth, tenantId), req));
    }

    @PostMapping("/dispatches/{id}/status")
    public SlmDispatch updateDispatchStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateDispatchStatusRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.updateDispatchStatus(LmsActor.from(auth, tenantId), id, req);
    }

    @PostMapping("/dispatches/{id}/acknowledge")
    public SlmDispatch acknowledge(
            @PathVariable UUID id,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.acknowledgeDispatch(LmsActor.from(auth, tenantId), id);
    }
}
