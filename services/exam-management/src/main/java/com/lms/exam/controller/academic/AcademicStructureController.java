package com.lms.exam.controller.academic;


import com.lms.exam.util.RequestCorrelationUtils;
import com.lms.exam.api.CorrelationIdFilter;
import com.lms.exam.application.ActorContext;
import com.lms.exam.bean.request.academic.AcademicStructureRequests.CreatePhaseRequest;
import com.lms.exam.bean.request.academic.AcademicStructureRequests.CreateSessionRequest;
import com.lms.exam.bean.request.academic.AcademicStructureRequests.CreateStructureRequest;
import com.lms.exam.bean.request.academic.AcademicStructureRequests.GenerateSessionsRequest;
import com.lms.exam.bean.request.academic.AcademicStructureRequests.SessionVersionRequest;
import com.lms.exam.bean.request.academic.AcademicStructureRequests.UpdateStructureStatusRequest;
import com.lms.exam.bean.response.academic.AcademicStructureResponses.AcademicYearResponse;
import com.lms.exam.bean.response.academic.AcademicStructureResponses.PhaseResponse;
import com.lms.exam.bean.response.academic.AcademicStructureResponses.SemesterResponse;
import com.lms.exam.bean.response.academic.AcademicStructureResponses.SessionResponse;
import com.lms.exam.bean.response.academic.AcademicStructureResponses.StructureResponse;
import com.lms.exam.service.academic.AcademicStructureService;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/academic")
@PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER', 'DEPARTMENT_ADMIN', 'FACULTY', 'EXAMINER', 'EVALUATOR', 'PROCTOR', 'INVIGILATOR', 'DEPARTMENT', 'CONSULTANT', 'TEAMLEADER', 'VENDOR', 'CANDIDATE')")
public class AcademicStructureController {
    private final AcademicStructureService service;
    private final ActorContext actor;
    private final TenantAccessValidator tenantAccess;

    public AcademicStructureController(
            AcademicStructureService service,
            ActorContext actor,
            TenantAccessValidator tenantAccess) {
        this.service = service;
        this.actor = actor;
        this.tenantAccess = tenantAccess;
    }

    @GetMapping("/structures")
    public Page<StructureResponse> listStructures(
            @RequestParam(required = false) UUID programmeOfferingId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken auth) {
        return service.listStructures(actor.organisationId(auth), programmeOfferingId, status, page, size);
    }

    @GetMapping("/structures/{structureId}")
    public StructureResponse getStructure(@PathVariable UUID structureId, JwtAuthenticationToken auth) {
        return service.getStructure(actor.organisationId(auth), structureId);
    }

    @PostMapping("/structures")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<StructureResponse> createStructure(
            @Valid @RequestBody CreateStructureRequest req, JwtAuthenticationToken auth, HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                service.createStructure(actor.organisationId(auth), actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req));
    }

    @PostMapping("/structures/{structureId}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public StructureResponse setStructureStatus(
            @PathVariable UUID structureId, @Valid @RequestBody UpdateStructureStatusRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.setStructureStatus(actor.organisationId(auth), structureId,
                actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req.version(), req.status());
    }

    @GetMapping("/structures/{structureId}/phases")
    public List<PhaseResponse> listPhases(@PathVariable UUID structureId, JwtAuthenticationToken auth) {
        return service.listPhases(actor.organisationId(auth), structureId);
    }

    @PostMapping("/structures/{structureId}/phases")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<PhaseResponse> addPhase(
            @PathVariable UUID structureId, @Valid @RequestBody CreatePhaseRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                service.addPhase(actor.organisationId(auth), structureId, actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req));
    }

    @PostMapping("/structures/{structureId}/generate-terms")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public List<AcademicYearResponse> generateTerms(
            @PathVariable UUID structureId, JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.generateTerms(actor.organisationId(auth), structureId, actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http));
    }

    @GetMapping("/structures/{structureId}/years")
    public List<AcademicYearResponse> listYears(@PathVariable UUID structureId, JwtAuthenticationToken auth) {
        return service.listYears(actor.organisationId(auth), structureId);
    }

    @GetMapping("/structures/{structureId}/semesters")
    public List<SemesterResponse> listSemesters(
            @PathVariable UUID structureId,
            @RequestParam(required = false) Integer academicYearNumber,
            @RequestParam(required = false) UUID phaseId,
            JwtAuthenticationToken auth) {
        return service.listSemesters(actor.organisationId(auth), structureId, academicYearNumber, phaseId);
    }

    @GetMapping("/sessions")
    public Page<SessionResponse> listSessions(
            @RequestParam(required = false) UUID universityId,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size,
            JwtAuthenticationToken auth) {
        UUID effectiveUni = universityId != null ? universityId : TenantContextHolder.currentUniversityId();
        if (effectiveUni != null) {
            tenantAccess.requireUniversityMatch(effectiveUni);
        }
        return service.listSessions(actor.organisationId(auth), effectiveUni, status, page, size);
    }

    @PostMapping("/sessions")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<SessionResponse> createSession(
            @Valid @RequestBody CreateSessionRequest req, JwtAuthenticationToken auth, HttpServletRequest http) {
        tenantAccess.requireUniversityMatch(req.universityId());
        return ResponseEntity.status(HttpStatus.CREATED).body(
                service.createSession(actor.organisationId(auth), actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req));
    }

    @PostMapping("/sessions/generate")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<List<SessionResponse>> generateSessions(
            @Valid @RequestBody GenerateSessionsRequest req, JwtAuthenticationToken auth, HttpServletRequest http) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                service.generateSessions(actor.organisationId(auth), actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req));
    }

    @PostMapping("/sessions/{sessionId}/set-current")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public SessionResponse setCurrentSession(
            @PathVariable UUID sessionId, @Valid @RequestBody SessionVersionRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        return service.setCurrentSession(actor.organisationId(auth), sessionId,
                actor.userId(auth), RequestCorrelationUtils.correlationIdOrNull(http), req.version());
    }
}
