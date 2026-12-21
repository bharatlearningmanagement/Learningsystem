package com.lms.exam.controller.proctoring.admitcardverification;

import com.lms.exam.service.proctoring.admitcardverification.AdmitCardUploadService;

import com.lms.exam.application.ActorContext;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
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
@RequestMapping("/api/v1/candidate/exams/{examId}/admit-card")
@PreAuthorize("hasRole('CANDIDATE')")
public class CandidateAdmitCardController {
    private final AdmitCardUploadService admitCards;
    private final ActorContext actor;

    public CandidateAdmitCardController(AdmitCardUploadService admitCards, ActorContext actor) {
        this.admitCards = admitCards;
        this.actor = actor;
    }

    @PostMapping(consumes = "multipart/form-data")
    public ResponseEntity<AdmitCardUploadService.AdmitCard> upload(@PathVariable UUID examId,
            @RequestPart("file") MultipartFile file,
            @RequestParam @NotBlank @Size(max = 200) String declaredName,
            @RequestParam @NotBlank @Size(max = 100) String declaredEnrolmentNumber,
            JwtAuthenticationToken authentication) throws IOException {
        AdmitCardUploadService.AdmitCard result = admitCards.upload(actor.organisationId(authentication), examId,
                actor.userId(authentication), file.getOriginalFilename(), file.getBytes(),
                declaredName, declaredEnrolmentNumber);
        return ResponseEntity.status(HttpStatus.CREATED).body(result);
    }

    @GetMapping
    public List<AdmitCardUploadService.AdmitCard> findOwn(@PathVariable UUID examId, JwtAuthenticationToken authentication) {
        return admitCards.findOwn(actor.organisationId(authentication), examId, actor.userId(authentication));
    }
}
