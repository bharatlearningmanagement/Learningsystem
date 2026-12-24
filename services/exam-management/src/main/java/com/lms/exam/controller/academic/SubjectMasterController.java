package com.lms.exam.controller.academic;

import com.lms.exam.api.CorrelationIdFilter;
import com.lms.exam.application.ActorContext;
import com.lms.exam.bean.request.academic.SubjectRequests.CreateMappingRequest;
import com.lms.exam.bean.request.academic.SubjectRequests.CreateSubjectRequest;
import com.lms.exam.bean.request.academic.SubjectRequests.StatusRequest;
import com.lms.exam.bean.request.academic.SubjectRequests.UpdateMappingRequest;
import com.lms.exam.bean.request.academic.SubjectRequests.UpdateSubjectRequest;
import com.lms.exam.bean.response.academic.SubjectResponses.MappingResponse;
import com.lms.exam.bean.response.academic.SubjectResponses.SubjectResponse;
import com.lms.exam.domain.academic.AcademicStatus;
import com.lms.exam.domain.academic.SubjectType;
import com.lms.exam.service.academic.SubjectMasterService;
import com.lms.exam.tenantmanagement.context.TenantAccessValidator;
import com.lms.exam.tenantmanagement.context.TenantContextHolder;
import jakarta.servlet.http.HttpServletRequest;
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
@PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER', 'DEPARTMENT_ADMIN', 'EXAMINER', 'EVALUATOR', 'PROCTOR', 'INVIGILATOR', 'DEPARTMENT', 'CONSULTANT', 'TEAMLEADER', 'CANDIDATE')")
public class SubjectMasterController {
    private final SubjectMasterService service;
    private final ActorContext actor;
    private final TenantAccessValidator tenantAccess;

    public SubjectMasterController(
            SubjectMasterService service,
            ActorContext actor,
            TenantAccessValidator tenantAccess) {
        this.service = service;
        this.actor = actor;
        this.tenantAccess = tenantAccess;
    }

    @GetMapping("/subjects")
    public Page<SubjectResponse> listSubjects(
            @RequestParam(required = false) UUID universityId,
            @RequestParam(required = false) SubjectType subjectType,
            @RequestParam(required = false) AcademicStatus status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken auth) {
        UUID effectiveUni = universityId != null ? universityId : TenantContextHolder.currentUniversityId();
        if (effectiveUni != null) {
            tenantAccess.requireUniversityMatch(effectiveUni);
        }
        return service.listSubjects(actor.organisationId(auth), effectiveUni, subjectType, status, q, page, size);
    }

    @PostMapping("/subjects")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<SubjectResponse> createSubject(
            @Valid @RequestBody CreateSubjectRequest req, JwtAuthenticationToken auth, HttpServletRequest http) {
        tenantAccess.requireUniversityMatch(req.universityId());
        return ResponseEntity.status(HttpStatus.CREATED).body(
                service.createSubject(actor.organisationId(auth), actor.userId(auth), corrId(http), req));
    }

    @PutMapping("/subjects/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public SubjectResponse updateSubject(
            @PathVariable UUID id, @Valid @RequestBody UpdateSubjectRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.updateSubject(actor.organisationId(auth), id, actor.userId(auth), corrId(http), req);
    }

    @PostMapping("/subjects/{id}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public SubjectResponse setSubjectStatus(
            @PathVariable UUID id, @Valid @RequestBody StatusRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.setSubjectStatus(actor.organisationId(auth), id, actor.userId(auth), corrId(http), req.version(), req.status());
    }

    @GetMapping("/programme-subject-mappings")
    public Page<MappingResponse> listMappings(
            @RequestParam(required = false) UUID programmeStructureId,
            @RequestParam(required = false) UUID semesterId,
            @RequestParam(required = false) UUID phaseId,
            @RequestParam(required = false) UUID subjectId,
            @RequestParam(required = false) Boolean isMandatory,
            @RequestParam(required = false) AcademicStatus status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken auth) {
        return service.listMappings(actor.organisationId(auth), programmeStructureId, semesterId, phaseId,
                subjectId, isMandatory, status, page, size);
    }

    @GetMapping("/programme-subject-mappings/{id}")
    public MappingResponse getMapping(@PathVariable UUID id, JwtAuthenticationToken auth) {
        return service.getMapping(actor.organisationId(auth), id);
    }

    @PostMapping("/programme-subject-mappings")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<MappingResponse> createMapping(
            @Valid @RequestBody CreateMappingRequest req, JwtAuthenticationToken auth, HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                service.createMapping(actor.organisationId(auth), actor.userId(auth), corrId(http), req));
    }

    @PutMapping("/programme-subject-mappings/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public MappingResponse updateMapping(
            @PathVariable UUID id, @Valid @RequestBody UpdateMappingRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.updateMapping(actor.organisationId(auth), id, actor.userId(auth), corrId(http), req);
    }

    @PostMapping("/programme-subject-mappings/{id}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public MappingResponse setMappingStatus(
            @PathVariable UUID id, @Valid @RequestBody StatusRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.setMappingStatus(actor.organisationId(auth), id, actor.userId(auth), corrId(http), req.version(), req.status());
    }

    private UUID corrId(HttpServletRequest request) {
        Object attr = request.getAttribute(CorrelationIdFilter.ATTRIBUTE_NAME);
        return attr instanceof UUID id ? id : null;
    }
}
