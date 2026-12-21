package com.lms.exam.controller;

import com.lms.exam.application.ActorContext;
import com.lms.exam.api.CorrelationIdFilter;
import com.lms.exam.entity.ExamExaminerDelegation;
import com.lms.exam.service.ExamDelegationService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/exams/{examId}/examiners")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN')")
public class ExamDelegationController {
    private final ExamDelegationService service;
    private final ActorContext actorContext;

    public ExamDelegationController(ExamDelegationService service, ActorContext actorContext) {
        this.service = service;
        this.actorContext = actorContext;
    }

    @GetMapping
    public List<DelegationResponse> list(@PathVariable UUID examId, JwtAuthenticationToken auth) {
        return service.list(actorContext.organisationId(auth), examId).stream().map(DelegationResponse::from).toList();
    }

    @PutMapping("/{examinerId}")
    public DelegationResponse grant(@PathVariable UUID examId, @PathVariable UUID examinerId,
                                    JwtAuthenticationToken auth, HttpServletRequest request) {
        return DelegationResponse.from(service.grant(actorContext.organisationId(auth), examId, examinerId,
                actorContext.userId(auth), correlationId(request)));
    }

    @DeleteMapping("/{examinerId}")
    public ResponseEntity<Void> revoke(@PathVariable UUID examId, @PathVariable UUID examinerId,
                                       JwtAuthenticationToken auth, HttpServletRequest request) {
        service.revoke(actorContext.organisationId(auth), examId, examinerId,
                actorContext.userId(auth), correlationId(request));
        return ResponseEntity.noContent().build();
    }

    private UUID correlationId(HttpServletRequest request) {
        Object value = request.getAttribute(CorrelationIdFilter.ATTRIBUTE_NAME);
        return value instanceof UUID id ? id : UUID.randomUUID();
    }

    public record DelegationResponse(UUID examId, UUID examinerId, UUID grantedBy, Instant grantedAt) {
        static DelegationResponse from(ExamExaminerDelegation delegation) {
            return new DelegationResponse(delegation.getExamId(), delegation.getExaminerId(),
                    delegation.getGrantedBy(), delegation.getGrantedAt());
        }
    }
}
