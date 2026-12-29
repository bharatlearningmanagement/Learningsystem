package com.lms.exam.controller.academic;


import com.lms.exam.util.RequestCorrelationUtils;
import com.lms.exam.api.CorrelationIdFilter;
import com.lms.exam.application.ActorContext;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateDegreeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateDepartmentRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateOfferingRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateProgrammeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateProgrammeTypeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateSpecialisationRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.StatusRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.UpdateDegreeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.UpdateDepartmentRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.UpdateOfferingRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.UpdateProgrammeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.UpdateProgrammeTypeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.UpdateSpecialisationRequest;
import com.lms.exam.bean.response.academic.AcademicMasterResponses.DegreeResponse;
import com.lms.exam.bean.response.academic.AcademicMasterResponses.DepartmentResponse;
import com.lms.exam.bean.response.academic.AcademicMasterResponses.OfferingResponse;
import com.lms.exam.bean.response.academic.AcademicMasterResponses.ProgrammeResponse;
import com.lms.exam.bean.response.academic.AcademicMasterResponses.ProgrammeTypeResponse;
import com.lms.exam.bean.response.academic.AcademicMasterResponses.SpecialisationResponse;
import com.lms.exam.service.academic.AcademicMasterService;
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
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'EXAMINER', 'EVALUATOR', 'PROCTOR', 'INVIGILATOR', 'DEPARTMENT', 'DEPARTMENT_ADMIN', 'FACULTY', 'CONSULTANT', 'TEAMLEADER', 'VENDOR', 'CANDIDATE', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
public class AcademicMasterController {
    private final AcademicMasterService service;
    private final ActorContext actor;
    private final TenantAccessValidator tenantAccess;

    public AcademicMasterController(
            AcademicMasterService service,
            ActorContext actor,
            TenantAccessValidator tenantAccess) {
        this.service = service;
        this.actor = actor;
        this.tenantAccess = tenantAccess;
    }

    // ---- Departments
    @GetMapping("/departments")
    public Page<DepartmentResponse> listDepartments(
            @RequestParam(required = false) UUID universityId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken auth) {
        UUID effectiveUni = universityId != null ? universityId : TenantContextHolder.currentUniversityId();
        if (effectiveUni != null) {
            tenantAccess.requireUniversityMatch(effectiveUni);
        }
        return service.listDepartments(actor.organisationId(auth), effectiveUni, status, q, page, size);
    }

    @PostMapping("/departments")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<DepartmentResponse> createDepartment(
            @Valid @RequestBody CreateDepartmentRequest req, JwtAuthenticationToken auth, HttpServletRequest http) {
        tenantAccess.requireUniversityMatch(req.universityId());
        return ResponseEntity.status(HttpStatus.CREATED).body(
                service.createDepartment(actor.organisationId(auth), actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req));
    }

    @PutMapping("/departments/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public DepartmentResponse updateDepartment(
            @PathVariable UUID id, @Valid @RequestBody UpdateDepartmentRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.updateDepartment(actor.organisationId(auth), id, actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req);
    }

    @PostMapping("/departments/{id}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public DepartmentResponse departmentStatus(
            @PathVariable UUID id, @Valid @RequestBody StatusRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.setDepartmentStatus(actor.organisationId(auth), id, actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req.version(), req.status());
    }

    // ---- Programme Types
    @GetMapping("/programme-types")
    public Page<ProgrammeTypeResponse> listProgrammeTypes(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken auth) {
        return service.listProgrammeTypes(actor.organisationId(auth), status, q, page, size);
    }

    @PostMapping("/programme-types")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<ProgrammeTypeResponse> createProgrammeType(
            @Valid @RequestBody CreateProgrammeTypeRequest req, JwtAuthenticationToken auth, HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                service.createProgrammeType(actor.organisationId(auth), actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req));
    }

    @PutMapping("/programme-types/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ProgrammeTypeResponse updateProgrammeType(
            @PathVariable UUID id, @Valid @RequestBody UpdateProgrammeTypeRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.updateProgrammeType(actor.organisationId(auth), id, actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req);
    }

    @PostMapping("/programme-types/{id}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ProgrammeTypeResponse programmeTypeStatus(
            @PathVariable UUID id, @Valid @RequestBody StatusRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.setProgrammeTypeStatus(actor.organisationId(auth), id, actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req.version(), req.status());
    }

    // ---- Degrees
    @GetMapping("/degrees")
    public Page<DegreeResponse> listDegrees(
            @RequestParam(required = false) String level,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken auth) {
        return service.listDegrees(actor.organisationId(auth), level, status, q, page, size);
    }

    @PostMapping("/degrees")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<DegreeResponse> createDegree(
            @Valid @RequestBody CreateDegreeRequest req, JwtAuthenticationToken auth, HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                service.createDegree(actor.organisationId(auth), actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req));
    }

    @PutMapping("/degrees/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public DegreeResponse updateDegree(
            @PathVariable UUID id, @Valid @RequestBody UpdateDegreeRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.updateDegree(actor.organisationId(auth), id, actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req);
    }

    @PostMapping("/degrees/{id}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public DegreeResponse degreeStatus(
            @PathVariable UUID id, @Valid @RequestBody StatusRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.setDegreeStatus(actor.organisationId(auth), id, actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req.version(), req.status());
    }

    // ---- Programmes
    @GetMapping("/programmes")
    public Page<ProgrammeResponse> listProgrammes(
            @RequestParam(required = false) UUID degreeId,
            @RequestParam(required = false) UUID programmeTypeId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken auth) {
        return service.listProgrammes(actor.organisationId(auth), degreeId, programmeTypeId, status, q, page, size);
    }

    @PostMapping("/programmes")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<ProgrammeResponse> createProgramme(
            @Valid @RequestBody CreateProgrammeRequest req, JwtAuthenticationToken auth, HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                service.createProgramme(actor.organisationId(auth), actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req));
    }

    @PutMapping("/programmes/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ProgrammeResponse updateProgramme(
            @PathVariable UUID id, @Valid @RequestBody UpdateProgrammeRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.updateProgramme(actor.organisationId(auth), id, actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req);
    }

    @PostMapping("/programmes/{id}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ProgrammeResponse programmeStatus(
            @PathVariable UUID id, @Valid @RequestBody StatusRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.setProgrammeStatus(actor.organisationId(auth), id, actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req.version(), req.status());
    }

    // ---- Specialisations
    @GetMapping("/specialisations")
    public Page<SpecialisationResponse> listSpecialisations(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken auth) {
        return service.listSpecialisations(actor.organisationId(auth), status, q, page, size);
    }

    @PostMapping("/specialisations")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<SpecialisationResponse> createSpecialisation(
            @Valid @RequestBody CreateSpecialisationRequest req, JwtAuthenticationToken auth, HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                service.createSpecialisation(actor.organisationId(auth), actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req));
    }

    @PutMapping("/specialisations/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public SpecialisationResponse updateSpecialisation(
            @PathVariable UUID id, @Valid @RequestBody UpdateSpecialisationRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.updateSpecialisation(actor.organisationId(auth), id, actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req);
    }

    @PostMapping("/specialisations/{id}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public SpecialisationResponse specialisationStatus(
            @PathVariable UUID id, @Valid @RequestBody StatusRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.setSpecialisationStatus(actor.organisationId(auth), id, actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req.version(), req.status());
    }

    // ---- Programme Offerings
    @GetMapping("/programme-offerings")
    public Page<OfferingResponse> listOfferings(
            @RequestParam(required = false) UUID universityId,
            @RequestParam(required = false) UUID departmentId,
            @RequestParam(required = false) UUID degreeId,
            @RequestParam(required = false) UUID programmeId,
            @RequestParam(required = false) UUID specialisationId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken auth) {
        UUID effectiveUni = universityId != null ? universityId : TenantContextHolder.currentUniversityId();
        if (effectiveUni != null) {
            tenantAccess.requireUniversityMatch(effectiveUni);
        }
        return service.listOfferings(actor.organisationId(auth), effectiveUni, departmentId, degreeId,
                programmeId, specialisationId, status, page, size);
    }

    @GetMapping("/programme-offerings/{id}")
    public OfferingResponse getOffering(@PathVariable UUID id, JwtAuthenticationToken auth) {
        return service.getOffering(actor.organisationId(auth), id);
    }

    @PostMapping("/programme-offerings")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<OfferingResponse> createOffering(
            @Valid @RequestBody CreateOfferingRequest req, JwtAuthenticationToken auth, HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                service.createOffering(actor.organisationId(auth), actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req));
    }

    @PutMapping("/programme-offerings/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public OfferingResponse updateOffering(
            @PathVariable UUID id, @Valid @RequestBody UpdateOfferingRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.updateOffering(actor.organisationId(auth), id, actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req);
    }

    @PostMapping("/programme-offerings/{id}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public OfferingResponse offeringStatus(
            @PathVariable UUID id, @Valid @RequestBody StatusRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.setOfferingStatus(actor.organisationId(auth), id, actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req.version(), req.status());
    }
}
