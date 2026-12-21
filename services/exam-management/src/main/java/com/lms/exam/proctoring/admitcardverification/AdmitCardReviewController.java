package com.lms.exam.proctoring.admitcardverification;

import com.lms.exam.application.ActorContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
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
@RequestMapping("/api/v1/exams/{examId}/admit-cards")
@PreAuthorize("hasAnyRole('ADMIN', 'SUPER_ADMIN')")
public class AdmitCardReviewController {
    private final AdmitCardVerificationService verification;
    private final ActorContext actor;

    public AdmitCardReviewController(AdmitCardVerificationService verification, ActorContext actor) {
        this.verification = verification;
        this.actor = actor;
    }

    public record ReviewRequest(@NotNull @Min(0) Long version,
            @NotNull @Pattern(regexp = "APPROVED|REJECTED") String status,
            @NotBlank @Size(max = 2000) String notes) {}

    @GetMapping
    public List<AdmitCardUploadService.AdmitCard> list(@PathVariable UUID examId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken authentication) {
        return verification.list(actor.organisationId(authentication), examId, page, size);
    }

    @GetMapping("/{admitCardId}/history")
    public List<AdmitCardVerificationService.AdmitCardVerification> history(@PathVariable UUID examId,
            @PathVariable UUID admitCardId, @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size, JwtAuthenticationToken authentication) {
        return verification.history(actor.organisationId(authentication), examId, admitCardId, page, size);
    }

    @PostMapping("/{admitCardId}/review")
    public AdmitCardUploadService.AdmitCard review(@PathVariable UUID examId, @PathVariable UUID admitCardId,
            @Valid @RequestBody ReviewRequest request, JwtAuthenticationToken authentication) {
        return verification.review(actor.organisationId(authentication), examId, admitCardId,
                actor.userId(authentication), request.version(), request.status(), request.notes());
    }
}
