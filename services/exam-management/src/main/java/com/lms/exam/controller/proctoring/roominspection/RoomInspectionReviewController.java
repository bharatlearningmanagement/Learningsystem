package com.lms.exam.controller.proctoring.roominspection;

import com.lms.exam.application.ActorContext;
import com.lms.exam.service.proctoring.roominspection.RoomInspectionReviewService;
import com.lms.exam.service.proctoring.roominspection.RoomInspectionService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/exams/{examId}/room-inspections")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN', 'PROCTOR', 'INVIGILATOR', 'EXAM_CONTROLLER', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN')")
public class RoomInspectionReviewController {
    private final RoomInspectionReviewService reviews;
    private final ActorContext actor;

    public RoomInspectionReviewController(RoomInspectionReviewService reviews, ActorContext actor) {
        this.reviews = reviews;
        this.actor = actor;
    }

    @GetMapping
    public List<RoomInspectionService.RoomInspection> list(
            @PathVariable UUID examId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken auth) {
        return reviews.list(actor.organisationId(auth), examId, page, size);
    }

    @GetMapping("/{inspectionId}/history")
    public List<RoomInspectionReviewService.HistoryEntry> history(
            @PathVariable UUID examId,
            @PathVariable UUID inspectionId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken auth) {
        return reviews.history(actor.organisationId(auth), examId, inspectionId, page, size);
    }

    @PostMapping("/{inspectionId}/review")
    public RoomInspectionService.RoomInspection review(
            @PathVariable UUID examId,
            @PathVariable UUID inspectionId,
            @Valid @RequestBody ReviewRequest request,
            JwtAuthenticationToken auth) {
        return reviews.review(actor.organisationId(auth), examId, inspectionId, actor.userId(auth),
                request.version(), request.decision(), request.notes());
    }

    public record ReviewRequest(long version, @NotBlank String decision, @NotBlank @Size(max = 2000) String notes) {}
}
