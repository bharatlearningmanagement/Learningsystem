package com.lms.exam.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.exam.bean.response.ExamAuditResponse;
import com.lms.exam.application.ActorContext;
import com.lms.exam.application.ApiException;
import com.lms.exam.repository.ExamAuditLogRepository;
import com.lms.exam.repository.ExaminationRepository;
import com.lms.exam.service.ExamAccessPolicy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/exams/{examId}/audit-logs")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'EXAMINER', 'EVALUATOR', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
public class ExamAuditController {
    private final ExaminationRepository examinations;
    private final ExamAuditLogRepository auditLogs;
    private final ActorContext actorContext;
    private final ExamAccessPolicy accessPolicy;
    private final ObjectMapper objectMapper;

    public ExamAuditController(ExaminationRepository examinations, ExamAuditLogRepository auditLogs,
                               ActorContext actorContext, ExamAccessPolicy accessPolicy,
                               ObjectMapper objectMapper) {
        this.examinations = examinations;
        this.auditLogs = auditLogs;
        this.actorContext = actorContext;
        this.accessPolicy = accessPolicy;
        this.objectMapper = objectMapper;
    }

    @GetMapping
    public Page<ExamAuditResponse> list(@PathVariable UUID examId,
                                        @RequestParam(defaultValue = "0") int page,
                                        @RequestParam(defaultValue = "50") int size,
                                        JwtAuthenticationToken authentication) {
        if (page < 0 || size < 1 || size > 100) {
            throw ApiException.badRequest("page must be >= 0 and size must be from 1 to 100");
        }
        var exam = examinations.findByIdAndOrganisationId(examId, actorContext.organisationId(authentication))
                .orElseThrow(() -> ApiException.notFound("Examination"));
        boolean administrator = authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_ADMIN") || "ROLE_UNIVERSITY_ADMIN".equals(authority.getAuthority()) || "ROLE_MULTI_UNIVERSITY_ADMIN".equals(authority.getAuthority()) || "ROLE_PLATFORM_SUPER_ADMIN".equals(authority.getAuthority()) || "ROLE_EXAM_CONTROLLER".equals(authority.getAuthority())
                        || authority.getAuthority().equals("ROLE_SUPER_ADMIN"));
        accessPolicy.requireAccess(exam, actorContext.userId(authentication), administrator);
        return auditLogs.findByExamIdOrderByCreatedAtDesc(examId,
                        PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt")))
                .map(log -> new ExamAuditResponse(log.getId(), log.getExamId(), log.getAction(),
                        log.getPerformedBy(), toPlain(log.getOldValues()), toPlain(log.getNewValues()),
                        log.getCorrelationId(), log.getCreatedAt()));
    }

    private Object toPlain(JsonNode node) {
        if (node == null || node.isNull()) return null;
        return objectMapper.convertValue(node, new TypeReference<Object>() {});
    }
}
