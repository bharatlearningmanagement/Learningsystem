package com.lms.exam.lms.controller;

import com.lms.exam.lms.dto.LmsDtos.CreateContentRequest;
import com.lms.exam.lms.dto.LmsDtos.UpdateContentRequest;
import com.lms.exam.lms.entity.LmsContent;
import com.lms.exam.lms.entity.LmsContentVersion;
import com.lms.exam.lms.security.LmsActor;
import com.lms.exam.lms.service.LmsContentService;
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
@RequestMapping("/api/v1/lms/content")
public class LmsContentController {
    private final LmsContentService service;

    public LmsContentController(LmsContentService service) {
        this.service = service;
    }

    @GetMapping("/me")
    public List<LmsContent> listForStudent(
            @RequestParam(required = false) UUID subjectId,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listForStudent(LmsActor.from(auth, tenantId), subjectId);
    }

    @GetMapping
    public Page<LmsContent> listForStaff(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listForStaff(LmsActor.from(auth, tenantId), PaginationUtils.page(page, size));
    }

    @PostMapping
    public ResponseEntity<LmsContent> create(
            @Valid @RequestBody CreateContentRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(LmsActor.from(auth, tenantId), req));
    }

    @PutMapping("/{id}")
    public LmsContent update(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateContentRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.update(LmsActor.from(auth, tenantId), id, req);
    }

    @PostMapping(value = "/{id}/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public LmsContent upload(
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.uploadFile(LmsActor.from(auth, tenantId), id, file);
    }

    @PostMapping("/{id}/publish")
    public LmsContent publish(
            @PathVariable UUID id,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.publish(LmsActor.from(auth, tenantId), id);
    }

    @PostMapping("/{id}/withdraw")
    public LmsContent withdraw(
            @PathVariable UUID id,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.withdraw(LmsActor.from(auth, tenantId), id);
    }

    @GetMapping("/{id}/versions")
    public List<LmsContentVersion> versions(
            @PathVariable UUID id,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listVersions(LmsActor.from(auth, tenantId), id);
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
}
