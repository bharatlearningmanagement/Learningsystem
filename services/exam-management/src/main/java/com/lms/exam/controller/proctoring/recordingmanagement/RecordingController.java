package com.lms.exam.controller.proctoring.recordingmanagement;

import com.lms.exam.application.ActorContext;
import com.lms.exam.service.proctoring.recordingmanagement.RecordingService;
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
public class RecordingController {
    private final RecordingService recordings;
    private final ActorContext actor;

    public RecordingController(RecordingService recordings, ActorContext actor) {
        this.recordings = recordings;
        this.actor = actor;
    }

    @PostMapping("/candidate/exams/{examId}/attempts/{attemptId}/recordings")
    @PreAuthorize("hasRole('CANDIDATE')")
    public ResponseEntity<RecordingService.Recording> start(
            @PathVariable UUID examId,
            @PathVariable UUID attemptId,
            @RequestParam(required = false) UUID sessionId,
            @RequestParam(defaultValue = "WEBCAM") String recordingType,
            JwtAuthenticationToken auth) {
        return ResponseEntity.status(HttpStatus.CREATED).body(recordings.startRecording(
                actor.organisationId(auth), examId, attemptId, sessionId, actor.userId(auth), recordingType));
    }

    @PostMapping(value = "/candidate/recordings/{recordingId}/chunks", consumes = "multipart/form-data")
    @PreAuthorize("hasRole('CANDIDATE')")
    public ResponseEntity<RecordingService.ChunkRecord> uploadChunk(
            @PathVariable UUID recordingId,
            @RequestParam int chunkSequence,
            @RequestParam(required = false) Integer durationMs,
            @RequestPart("file") MultipartFile file,
            JwtAuthenticationToken auth) throws IOException {
        return ResponseEntity.status(HttpStatus.CREATED).body(recordings.uploadChunk(
                actor.organisationId(auth), recordingId, actor.userId(auth), chunkSequence,
                file.getOriginalFilename(), file.getBytes(), durationMs));
    }

    @PostMapping("/candidate/recordings/{recordingId}/finalize")
    @PreAuthorize("hasAnyRole('CANDIDATE', 'ADMIN', 'SUPER_ADMIN', 'PROCTOR', 'INVIGILATOR', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public RecordingService.Recording finalizeRecording(
            @PathVariable UUID recordingId,
            @RequestParam(required = false) Integer expectedChunks,
            JwtAuthenticationToken auth) {
        return recordings.finalizeRecording(
                actor.organisationId(auth), recordingId, actor.userId(auth), expectedChunks);
    }

    @GetMapping("/exams/{examId}/recordings")
    @PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'PROCTOR', 'INVIGILATOR', 'EXAM_CONTROLLER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN')")
    public List<RecordingService.Recording> listByExam(
            @PathVariable UUID examId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken auth) {
        return recordings.listByExam(actor.organisationId(auth), examId, page, size);
    }

    @GetMapping("/recordings/{recordingId}/chunks")
    @PreAuthorize("hasAnyRole('CANDIDATE', 'ADMIN', 'SUPER_ADMIN', 'PROCTOR', 'INVIGILATOR', 'EXAM_CONTROLLER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN')")
    public List<RecordingService.ChunkRecord> chunks(@PathVariable UUID recordingId, JwtAuthenticationToken auth) {
        return recordings.listChunks(actor.organisationId(auth), recordingId);
    }

    @GetMapping("/recordings/{recordingId}/missing-chunks")
    @PreAuthorize("hasAnyRole('CANDIDATE', 'ADMIN', 'SUPER_ADMIN', 'PROCTOR', 'INVIGILATOR', 'EXAM_CONTROLLER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN')")
    public List<Integer> missingChunks(@PathVariable UUID recordingId, JwtAuthenticationToken auth) {
        return recordings.findMissingChunkSequences(actor.organisationId(auth), recordingId);
    }
}
