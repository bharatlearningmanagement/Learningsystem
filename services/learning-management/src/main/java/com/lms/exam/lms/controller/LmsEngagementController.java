package com.lms.exam.lms.controller;

import com.lms.exam.lms.dto.LmsDtos.*;
import com.lms.exam.lms.entity.*;
import com.lms.exam.lms.security.LmsActor;
import com.lms.exam.lms.service.LmsEngagementService;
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
@RequestMapping("/api/v1/lms")
public class LmsEngagementController {
    private final LmsEngagementService service;

    public LmsEngagementController(LmsEngagementService service) {
        this.service = service;
    }

    // ---- Announcements ----
    @GetMapping("/announcements/me")
    public List<LmsAnnouncement> myAnnouncements(
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listAnnouncementsForStudent(LmsActor.from(auth, tenantId));
    }

    @GetMapping("/announcements")
    public Page<LmsAnnouncement> listAnnouncements(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listAnnouncementsForStaff(LmsActor.from(auth, tenantId), PaginationUtils.page(page, size));
    }

    @PostMapping("/announcements")
    public ResponseEntity<LmsAnnouncement> createAnnouncement(
            @Valid @RequestBody CreateAnnouncementRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.createAnnouncement(LmsActor.from(auth, tenantId), req));
    }

    @PostMapping("/announcements/{id}/archive")
    public LmsAnnouncement archiveAnnouncement(
            @PathVariable UUID id,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.archiveAnnouncement(LmsActor.from(auth, tenantId), id);
    }

    // ---- Activities & Progress ----
    @GetMapping("/activities/me")
    public List<LmsActivity> myActivities(
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listActivitiesForStudent(LmsActor.from(auth, tenantId));
    }

    @GetMapping("/activities")
    public Page<LmsActivity> listActivities(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listActivitiesForStaff(LmsActor.from(auth, tenantId), PaginationUtils.page(page, size));
    }

    @PostMapping("/activities")
    public ResponseEntity<LmsActivity> createActivity(
            @Valid @RequestBody CreateActivityRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.createActivity(LmsActor.from(auth, tenantId), req));
    }

    @PutMapping("/activities/{id}")
    public LmsActivity updateActivity(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateActivityRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.updateActivity(LmsActor.from(auth, tenantId), id, req);
    }

    @PostMapping("/activities/{id}/archive")
    public LmsActivity archiveActivity(
            @PathVariable UUID id,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.archiveActivity(LmsActor.from(auth, tenantId), id);
    }

    @GetMapping("/progress/me")
    public List<LmsLearningProgress> myProgress(
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.myProgress(LmsActor.from(auth, tenantId));
    }

    @GetMapping("/progress/subjects")
    public List<SubjectProgressSummary> mySubjectProgress(
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.mySubjectProgress(LmsActor.from(auth, tenantId));
    }

    @PostMapping("/progress/complete")
    public LmsLearningProgress markComplete(
            @Valid @RequestBody CompleteItemRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.markItemComplete(LmsActor.from(auth, tenantId), req);
    }

    // ---- Assignments & Submissions ----
    @GetMapping("/assignments/me")
    public List<LmsAssignment> myAssignments(
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listAssignmentsForStudent(LmsActor.from(auth, tenantId));
    }

    @GetMapping("/assignments")
    public Page<LmsAssignment> listAssignments(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listAssignmentsForStaff(LmsActor.from(auth, tenantId), PaginationUtils.page(page, size));
    }

    @PostMapping("/assignments")
    public ResponseEntity<LmsAssignment> createAssignment(
            @Valid @RequestBody CreateAssignmentRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.createAssignment(LmsActor.from(auth, tenantId), req));
    }

    @PostMapping("/assignments/{id}/publish")
    public LmsAssignment publishAssignment(
            @PathVariable UUID id,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.publishAssignment(LmsActor.from(auth, tenantId), id);
    }

    @PutMapping("/assignments/{id}")
    public LmsAssignment updateAssignment(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateAssignmentRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.updateAssignment(LmsActor.from(auth, tenantId), id, req);
    }

    @PostMapping("/assignments/{id}/close")
    public LmsAssignment closeAssignment(
            @PathVariable UUID id,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.closeAssignment(LmsActor.from(auth, tenantId), id);
    }

    @PostMapping(value = "/assignments/{id}/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public LmsAssignment uploadAssignmentAttachment(
            @PathVariable UUID id,
            @RequestPart("file") MultipartFile file,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.uploadAssignmentAttachment(LmsActor.from(auth, tenantId), id, file);
    }

    @GetMapping("/assignments/{id}/download")
    public ResponseEntity<byte[]> downloadAssignmentAttachment(
            @PathVariable UUID id,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        StoredBinary bin = service.downloadAssignmentAttachment(LmsActor.from(auth, tenantId), id);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(bin.contentType() == null ? "application/octet-stream" : bin.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(bin.fileName()).build().toString())
                .body(bin.bytes());
    }

    @PostMapping(value = "/assignments/{id}/submissions", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<LmsAssignmentSubmission> submitAssignment(
            @PathVariable UUID id,
            @RequestParam(value = "submissionText", required = false) String submissionText,
            @RequestPart(value = "file", required = false) MultipartFile file,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.submitAssignment(LmsActor.from(auth, tenantId), id, submissionText, file));
    }

    @GetMapping("/submissions/me")
    public List<LmsAssignmentSubmission> mySubmissions(
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.mySubmissions(LmsActor.from(auth, tenantId));
    }

    @GetMapping("/assignments/{id}/submissions")
    public Page<LmsAssignmentSubmission> listSubmissions(
            @PathVariable UUID id,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listSubmissionsForStaff(LmsActor.from(auth, tenantId), id, PaginationUtils.page(page, size));
    }

    @PostMapping("/submissions/{submissionId}/review")
    public LmsAssignmentSubmission reviewSubmission(
            @PathVariable UUID submissionId,
            @Valid @RequestBody ReviewSubmissionRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.reviewSubmission(LmsActor.from(auth, tenantId), submissionId, req);
    }

    @GetMapping("/submissions/{submissionId}/download")
    public ResponseEntity<byte[]> downloadSubmission(
            @PathVariable UUID submissionId,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        StoredBinary bin = service.downloadSubmissionFile(LmsActor.from(auth, tenantId), submissionId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(bin.contentType() == null ? "application/octet-stream" : bin.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(bin.fileName()).build().toString())
                .body(bin.bytes());
    }

    // ---- Academic Support ----
    @GetMapping("/support")
    public Page<LmsSupportRequest> listSupport(
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listSupportRequests(LmsActor.from(auth, tenantId), status, PaginationUtils.page(page, size));
    }

    @PostMapping("/support")
    public ResponseEntity<LmsSupportRequest> createSupport(
            @Valid @RequestBody CreateSupportRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.createSupportRequest(LmsActor.from(auth, tenantId), req));
    }

    @GetMapping("/support/{id}/responses")
    public List<LmsSupportResponse> listResponses(
            @PathVariable UUID id,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.listSupportResponses(LmsActor.from(auth, tenantId), id);
    }

    @PostMapping("/support/{id}/responses")
    public ResponseEntity<LmsSupportResponse> addResponse(
            @PathVariable UUID id,
            @Valid @RequestBody SupportResponseRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.addSupportResponse(LmsActor.from(auth, tenantId), id, req));
    }

    @PostMapping("/support/{id}/status")
    public LmsSupportRequest updateSupportStatus(
            @PathVariable UUID id,
            @Valid @RequestBody UpdateSupportStatusRequest req,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.updateSupportStatus(LmsActor.from(auth, tenantId), id, req);
    }

    // ---- Reports & Internal Component Evidence ----
    @GetMapping("/reports/summary")
    public LmsReportSummary reportSummary(
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.reportSummary(LmsActor.from(auth, tenantId));
    }

    @GetMapping("/reports/internal-components")
    public List<InternalComponentEvidence> internalComponents(
            @RequestParam(required = false) UUID subjectId,
            @RequestParam(required = false) UUID semesterId,
            JwtAuthenticationToken auth,
            @RequestHeader(value = "X-Tenant-Id", required = false) String tenantId) {
        return service.internalComponentEvidence(LmsActor.from(auth, tenantId), subjectId, semesterId);
    }
}
