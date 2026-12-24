package com.lms.exam.controller.proctoring.screenshotmanagement;

import com.lms.exam.application.ActorContext;
import com.lms.exam.service.proctoring.screenshotmanagement.ScreenshotEvidenceService;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
public class ScreenshotController {
    private final ScreenshotEvidenceService screenshots;
    private final ActorContext actor;

    public ScreenshotController(ScreenshotEvidenceService screenshots, ActorContext actor) {
        this.screenshots = screenshots;
        this.actor = actor;
    }

    @PostMapping(value = "/exams/{examId}/attempts/{attemptId}/screenshots", consumes = "multipart/form-data")
    @PreAuthorize("hasAnyRole('CANDIDATE', 'ADMIN', 'SUPER_ADMIN', 'PROCTOR', 'INVIGILATOR', 'EXAM_CONTROLLER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN')")
    public ResponseEntity<ScreenshotEvidenceService.Screenshot> upload(
            @PathVariable UUID examId,
            @PathVariable UUID attemptId,
            @RequestParam(required = false) UUID sessionId,
            @RequestParam UUID candidateId,
            @RequestParam String source,
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) String candidateDescription,
            @RequestParam(required = false) String eventDescription,
            JwtAuthenticationToken auth) throws IOException {
        ScreenshotEvidenceService.Screenshot created = screenshots.upload(
                actor.organisationId(auth), examId, attemptId, sessionId, candidateId,
                actor.userId(auth), source, file.getOriginalFilename(), file.getBytes(),
                candidateDescription, eventDescription);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping("/exams/{examId}/screenshots")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'PROCTOR', 'INVIGILATOR', 'EXAM_CONTROLLER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN')")
    public List<ScreenshotEvidenceService.Screenshot> listByExam(
            @PathVariable UUID examId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken auth) {
        return screenshots.listByExam(actor.organisationId(auth), examId, page, size);
    }
}
