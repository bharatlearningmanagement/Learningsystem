package com.lms.exam.controller.proctoring.roominspection;

import com.lms.exam.application.ActorContext;
import com.lms.exam.service.proctoring.roominspection.RoomInspectionRecordingService;
import com.lms.exam.service.proctoring.roominspection.RoomInspectionService;
import java.io.IOException;
import java.util.List;
import java.util.Map;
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
@RequestMapping("/api/v1/candidate/exams/{examId}/room-inspection")
@PreAuthorize("hasRole('CANDIDATE')")
public class CandidateRoomInspectionController {
    private final RoomInspectionService inspections;
    private final RoomInspectionRecordingService recordings;
    private final ActorContext actor;

    public CandidateRoomInspectionController(
            RoomInspectionService inspections, RoomInspectionRecordingService recordings, ActorContext actor) {
        this.inspections = inspections;
        this.recordings = recordings;
        this.actor = actor;
    }

    @GetMapping("/instructions")
    public Map<String, Object> instructions() {
        return Map.of(
                "steps", RoomInspectionService.GUIDED_STEPS,
                "notice", "A standard webcam cannot capture an entire room in a single 360-degree view. "
                        + "Follow the guided camera repositioning steps. Video submission does not guarantee complete coverage.");
    }

    @PostMapping("/start")
    public RoomInspectionService.RoomInspection start(@PathVariable UUID examId, JwtAuthenticationToken auth) {
        return inspections.start(actor.organisationId(auth), examId, actor.userId(auth));
    }

    @PostMapping(consumes = "multipart/form-data")
    public ResponseEntity<RoomInspectionService.RoomInspection> upload(
            @PathVariable UUID examId,
            @RequestPart("file") MultipartFile file,
            @RequestParam List<String> completedSteps,
            @RequestParam(required = false) String candidateNotes,
            JwtAuthenticationToken auth) throws IOException {
        RoomInspectionService.RoomInspection result = recordings.uploadRecording(
                actor.organisationId(auth), examId, actor.userId(auth),
                file.getOriginalFilename(), file.getBytes(), completedSteps, candidateNotes);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    @GetMapping
    public List<RoomInspectionService.RoomInspection> findOwn(@PathVariable UUID examId, JwtAuthenticationToken auth) {
        return inspections.findOwn(actor.organisationId(auth), examId, actor.userId(auth));
    }
}
