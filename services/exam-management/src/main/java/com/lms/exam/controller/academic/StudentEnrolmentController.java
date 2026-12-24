package com.lms.exam.controller.academic;

import com.lms.exam.application.ActorContext;
import com.lms.exam.bean.request.academic.StudentEnrolmentRequests.CreateEnrolmentRequest;
import com.lms.exam.bean.request.academic.StudentEnrolmentRequests.EnrolmentStatusRequest;
import com.lms.exam.bean.request.academic.StudentEnrolmentRequests.PromoteRequest;
import com.lms.exam.bean.request.academic.StudentEnrolmentRequests.UpdateBacklogsRequest;
import com.lms.exam.bean.response.academic.StudentEnrolmentResponses.EligibilityResponse;
import com.lms.exam.bean.response.academic.StudentEnrolmentResponses.ProgressionEntryResponse;
import com.lms.exam.bean.response.academic.StudentEnrolmentResponses.StudentEnrolmentResponse;
import com.lms.exam.domain.academic.StudentEnrolmentStatus;
import com.lms.exam.service.academic.StudentEnrolmentService;
import com.lms.exam.tenantmanagement.context.TenantAccessValidator;
import com.lms.exam.tenantmanagement.context.TenantContextHolder;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/academic/enrolments")
@PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER', 'DEPARTMENT_ADMIN', 'DEPARTMENT', 'EXAMINER', 'EVALUATOR', 'CANDIDATE')")
public class StudentEnrolmentController {
    private final StudentEnrolmentService service;
    private final ActorContext actor;
    private final TenantAccessValidator tenantAccess;

    public StudentEnrolmentController(
            StudentEnrolmentService service,
            ActorContext actor,
            TenantAccessValidator tenantAccess) {
        this.service = service;
        this.actor = actor;
        this.tenantAccess = tenantAccess;
    }

    @GetMapping("/me")
    @PreAuthorize("hasRole('CANDIDATE')")
    public List<StudentEnrolmentResponse> myEnrolments(JwtAuthenticationToken auth) {
        return service.listForStudent(actor.organisationId(auth), actor.userId(auth));
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER', 'DEPARTMENT_ADMIN', 'DEPARTMENT', 'EXAMINER', 'EVALUATOR')")
    public Page<StudentEnrolmentResponse> list(
            @RequestParam(required = false) UUID universityId,
            @RequestParam(required = false) UUID programmeOfferingId,
            @RequestParam(required = false) UUID semesterId,
            @RequestParam(required = false) StudentEnrolmentStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken auth) {
        UUID effectiveUni = universityId != null ? universityId : TenantContextHolder.currentUniversityId();
        if (effectiveUni != null) {
            tenantAccess.requireUniversityMatch(effectiveUni);
        }
        return service.list(actor.organisationId(auth), effectiveUni, programmeOfferingId, semesterId, status, page, size);
    }

    @GetMapping("/eligibility")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER', 'DEPARTMENT_ADMIN', 'DEPARTMENT', 'EXAMINER', 'EVALUATOR')")
    public EligibilityResponse eligibility(
            @RequestParam UUID studentId,
            @RequestParam UUID programmeStructureId,
            @RequestParam(required = false) UUID semesterId,
            JwtAuthenticationToken auth) {
        return service.checkExamEligibility(actor.organisationId(auth), studentId, programmeStructureId, semesterId);
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER', 'DEPARTMENT_ADMIN', 'DEPARTMENT', 'EXAMINER', 'EVALUATOR')")
    public StudentEnrolmentResponse get(@PathVariable UUID id, JwtAuthenticationToken auth) {
        return service.get(actor.organisationId(auth), id);
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<StudentEnrolmentResponse> enrol(
            @Valid @RequestBody CreateEnrolmentRequest req, JwtAuthenticationToken auth) {
        tenantAccess.requireUniversityMatch(req.universityId());
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.enrol(actor.organisationId(auth), actor.userId(auth), req));
    }

    @PostMapping("/{id}/promote")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER')")
    public StudentEnrolmentResponse promote(
            @PathVariable UUID id, @Valid @RequestBody PromoteRequest req, JwtAuthenticationToken auth) {
        return service.promote(actor.organisationId(auth), id, actor.userId(auth), req);
    }

    @PostMapping("/{id}/backlogs")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER')")
    public StudentEnrolmentResponse updateBacklogs(
            @PathVariable UUID id, @Valid @RequestBody UpdateBacklogsRequest req, JwtAuthenticationToken auth) {
        return service.updateBacklogs(actor.organisationId(auth), id, actor.userId(auth), req);
    }

    @PostMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER')")
    public StudentEnrolmentResponse changeStatus(
            @PathVariable UUID id, @Valid @RequestBody EnrolmentStatusRequest req, JwtAuthenticationToken auth) {
        return service.changeStatus(actor.organisationId(auth), id, actor.userId(auth), req);
    }

    @GetMapping("/{id}/progression")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER', 'DEPARTMENT_ADMIN', 'DEPARTMENT', 'EXAMINER', 'EVALUATOR')")
    public List<ProgressionEntryResponse> progression(@PathVariable UUID id, JwtAuthenticationToken auth) {
        return service.progressionHistory(actor.organisationId(auth), id);
    }
}
