package com.lms.exam.enrollment;

import com.lms.exam.application.ActorContext;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/enrollments")
@PreAuthorize("hasRole('CANDIDATE')")
public class EnrollmentController {
    private final EnrollmentService service;
    private final ActorContext actor;

    public EnrollmentController(EnrollmentService service, ActorContext actor) {
        this.service = service;
        this.actor = actor;
    }

    public record ApplicationRequest(@NotNull UUID institutionId, @NotNull UUID courseId,
            @NotNull @Pattern(regexp = "[0-9]{4}-[0-9]{4}") String academicYear,
            @Min(1) @Max(30) int semester) {
        EnrollmentService.Details details() {
            return new EnrollmentService.Details(institutionId, courseId, academicYear, semester);
        }
    }
    public record VersionRequest(@NotNull @Min(0) Long version) {}
    public record UpdateRequest(@NotNull @Min(0) Long version, @NotNull @Valid ApplicationRequest application) {}

    @PostMapping
    public ResponseEntity<EnrollmentService.Application> create(@Valid @RequestBody ApplicationRequest request,
            JwtAuthenticationToken authentication) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.create(actor.organisationId(authentication),
                actor.userId(authentication), request.details()));
    }

    @GetMapping("/me")
    public List<EnrollmentService.Application> mine(@RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size, JwtAuthenticationToken authentication) {
        return service.mine(actor.organisationId(authentication), actor.userId(authentication), page, size);
    }

    @GetMapping("/{id}")
    public EnrollmentService.Application get(@PathVariable UUID id, JwtAuthenticationToken authentication) {
        return service.get(actor.organisationId(authentication), id, actor.userId(authentication));
    }

    @PutMapping("/{id}")
    public EnrollmentService.Application update(@PathVariable UUID id, @Valid @RequestBody UpdateRequest request,
            JwtAuthenticationToken authentication) {
        return service.update(actor.organisationId(authentication), actor.userId(authentication), id,
                request.version(), request.application().details());
    }

    @PostMapping("/{id}/submit")
    public EnrollmentService.Application submit(@PathVariable UUID id, @Valid @RequestBody VersionRequest request,
            JwtAuthenticationToken authentication) {
        return service.submit(actor.organisationId(authentication), actor.userId(authentication), id, request.version());
    }
}
