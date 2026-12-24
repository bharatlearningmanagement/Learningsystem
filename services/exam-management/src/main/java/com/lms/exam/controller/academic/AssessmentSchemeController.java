package com.lms.exam.controller.academic;

import com.lms.exam.application.ActorContext;
import com.lms.exam.bean.request.academic.AssessmentSchemeRequests.ApproveSchemeRequest;
import com.lms.exam.bean.request.academic.AssessmentSchemeRequests.CreateSchemeRequest;
import com.lms.exam.bean.request.academic.AssessmentSchemeRequests.LinkExamAcademicRequest;
import com.lms.exam.bean.response.academic.AssessmentSchemeResponses.ExamAcademicLinkResponse;
import com.lms.exam.bean.response.academic.AssessmentSchemeResponses.GeneratedExamCodeResponse;
import com.lms.exam.bean.response.academic.AssessmentSchemeResponses.SchemeResponse;
import com.lms.exam.service.academic.AssessmentSchemeService;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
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

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/academic")
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'EXAMINER', 'EVALUATOR', 'DEPARTMENT', 'DEPARTMENT_ADMIN', 'FACULTY', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
public class AssessmentSchemeController {
    private final AssessmentSchemeService service;
    private final ActorContext actor;

    public AssessmentSchemeController(AssessmentSchemeService service, ActorContext actor) {
        this.service = service;
        this.actor = actor;
    }

    @GetMapping("/assessment-schemes")
    public Page<SchemeResponse> list(
            @RequestParam(required = false) UUID programmeStructureId,
            @RequestParam(required = false) UUID programmeSubjectMappingId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken auth) {
        return service.list(actor.organisationId(auth), programmeStructureId, programmeSubjectMappingId, status, page, size);
    }

    @GetMapping("/assessment-schemes/{schemeId}")
    public SchemeResponse get(@PathVariable UUID schemeId, JwtAuthenticationToken auth) {
        return service.get(actor.organisationId(auth), schemeId);
    }

    @PostMapping("/assessment-schemes")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<SchemeResponse> create(
            @Valid @RequestBody CreateSchemeRequest req, JwtAuthenticationToken auth) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(actor.organisationId(auth), actor.userId(auth), req));
    }

    @PostMapping("/assessment-schemes/{schemeId}/approve")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public SchemeResponse approve(
            @PathVariable UUID schemeId, @Valid @RequestBody ApproveSchemeRequest req, JwtAuthenticationToken auth) {
        return service.approve(actor.organisationId(auth), schemeId, actor.userId(auth), req.version(), req.remarks());
    }

    @GetMapping("/exams/generate-code")
    public GeneratedExamCodeResponse generateCode(
            @RequestParam UUID academicSessionId,
            @RequestParam UUID programmeSubjectMappingId,
            JwtAuthenticationToken auth) {
        return new GeneratedExamCodeResponse(
                service.generateExamCode(actor.organisationId(auth), academicSessionId, programmeSubjectMappingId));
    }

    @GetMapping("/exams/{examId}/academic-link")
    public ExamAcademicLinkResponse getExamLink(@PathVariable UUID examId, JwtAuthenticationToken auth) {
        return service.getExamLink(actor.organisationId(auth), examId);
    }

    @PutMapping("/exams/{examId}/academic-link")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ExamAcademicLinkResponse linkExam(
            @PathVariable UUID examId, @Valid @RequestBody LinkExamAcademicRequest req, JwtAuthenticationToken auth) {
        return service.linkExam(actor.organisationId(auth), examId, actor.userId(auth), req);
    }
}
