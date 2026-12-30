package com.lms.exam.role.controller;

import com.lms.exam.query.metadata.ResolvedFilterMetadataResponse;
import com.lms.exam.query.model.*;
import com.lms.exam.role.config.CorrelationIdFilter;
import com.lms.exam.role.domain.AcademicStatus;
import com.lms.exam.role.dto.DepartmentDtos.CreateDepartmentRequest;
import com.lms.exam.role.dto.DepartmentDtos.DepartmentResponse;
import com.lms.exam.role.dto.DepartmentDtos.StatusRequest;
import com.lms.exam.role.dto.DepartmentDtos.UpdateDepartmentRequest;
import com.lms.exam.role.query.RoleQuerySchemas;
import com.lms.exam.role.query.RoleSecurityQueryHelper;
import com.lms.exam.role.query.RoleUnifiedQueryEngine;
import com.lms.exam.role.security.ActorContext;
import com.lms.exam.role.security.TenantContextHolder;
import com.lms.exam.role.service.DepartmentService;
import com.lms.exam.role.validator.TenantAccessValidator;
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
@RequestMapping({"/api/v1/departments", "/api/v1/academic/departments", "/api/v1/role-management/departments"})
@PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'EXAMINER', 'EVALUATOR', 'PROCTOR', 'INVIGILATOR', 'DEPARTMENT', 'DEPARTMENT_ADMIN', 'FACULTY', 'CONSULTANT', 'TEAMLEADER', 'VENDOR', 'CANDIDATE', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
public class DepartmentController {
    private final DepartmentService service;
    private final ActorContext actor;
    private final TenantAccessValidator tenantAccess;
    private final RoleUnifiedQueryEngine queryEngine;

    public DepartmentController(
            DepartmentService service,
            ActorContext actor,
            TenantAccessValidator tenantAccess,
            RoleUnifiedQueryEngine queryEngine) {
        this.service = service;
        this.actor = actor;
        this.tenantAccess = tenantAccess;
        this.queryEngine = queryEngine;
    }

    @GetMapping("/metadata")
    public ResolvedFilterMetadataResponse metadata(JwtAuthenticationToken auth) {
        var roles = RoleSecurityQueryHelper.callerRoles(auth);
        return queryEngine.metadata(RoleQuerySchemas.RES_DEPARTMENTS, roles, RoleSecurityQueryHelper.canExportAllAuthorised(roles));
    }

    @PostMapping("/query")
    public UnifiedQueryResponse<java.util.Map<String, Object>> unifiedQuery(
            @RequestBody(required = false) UnifiedQueryRequest request,
            JwtAuthenticationToken auth) {
        var scope = resolveScope(auth);
        return queryEngine.query(RoleQuerySchemas.RES_DEPARTMENTS, request, RoleSecurityQueryHelper.callerRoles(auth), scope.clauses(), scope.params());
    }

    @PostMapping("/count")
    public CountResponse unifiedCount(
            @RequestBody(required = false) UnifiedQueryRequest request,
            JwtAuthenticationToken auth) {
        var scope = resolveScope(auth);
        return queryEngine.count(RoleQuerySchemas.RES_DEPARTMENTS, request, RoleSecurityQueryHelper.callerRoles(auth), scope.clauses(), scope.params());
    }

    @PostMapping("/exports")
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER', 'DEPARTMENT_ADMIN', 'DEPARTMENT')")
    public ResponseEntity<?> unifiedExport(@RequestBody ExportRequest request, JwtAuthenticationToken auth) {
        var scope = resolveScope(auth);
        var roles = RoleSecurityQueryHelper.callerRoles(auth);
        var outcome = queryEngine.executeExport(
                RoleQuerySchemas.RES_DEPARTMENTS, request, scope.orgId(), scope.uniId(),
                actor.userId(auth), RoleSecurityQueryHelper.primaryRole(auth), roles,
                RoleSecurityQueryHelper.canExportAllAuthorised(roles), scope.clauses(), scope.params(), "/api/v1/departments/exports/jobs"
        );
        return RoleSecurityQueryHelper.toExportResponse(outcome);
    }

    @GetMapping("/exports/jobs/{jobId}")
    public ExportJobView exportJob(@PathVariable UUID jobId, JwtAuthenticationToken auth) {
        var scope = resolveScope(auth);
        return queryEngine.getExportJob(jobId, actor.userId(auth), scope.uniId(),
                RoleSecurityQueryHelper.canExportAllAuthorised(RoleSecurityQueryHelper.callerRoles(auth)), "/api/v1/departments/exports/jobs");
    }

    @GetMapping("/exports/jobs/{jobId}/download")
    public ResponseEntity<byte[]> downloadExportJob(@PathVariable UUID jobId, JwtAuthenticationToken auth) {
        var scope = resolveScope(auth);
        return RoleSecurityQueryHelper.toDownloadResponse(queryEngine.downloadJob(jobId, actor.userId(auth), scope.uniId(),
                RoleSecurityQueryHelper.canExportAllAuthorised(RoleSecurityQueryHelper.callerRoles(auth)), "/api/v1/departments/exports/jobs"));
    }

    private record Scope(UUID orgId, UUID uniId, java.util.List<String> clauses, java.util.List<Object> params) {}

    private Scope resolveScope(JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        UUID uniId = TenantContextHolder.currentUniversityId();
        if (uniId != null) tenantAccess.requireUniversityMatch(uniId);
        java.util.List<String> clauses = new java.util.ArrayList<>();
        java.util.List<Object> params = new java.util.ArrayList<>();
        clauses.add("d.organisation_id = ?");
        params.add(orgId);
        if (uniId != null) {
            clauses.add("d.university_id = ?");
            params.add(uniId);
        }
        return new Scope(orgId, uniId, clauses, params);
    }

    @GetMapping
    public Page<DepartmentResponse> listDepartments(
            @RequestParam(required = false) UUID universityId,
            @RequestParam(required = false) AcademicStatus status,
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

    @GetMapping("/{id}")
    public DepartmentResponse getDepartment(@PathVariable UUID id, JwtAuthenticationToken auth) {
        DepartmentResponse dept = service.getDepartment(actor.organisationId(auth), id);
        tenantAccess.requireUniversityMatch(dept.universityId());
        return dept;
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<DepartmentResponse> createDepartment(
            @Valid @RequestBody CreateDepartmentRequest req, JwtAuthenticationToken auth, HttpServletRequest http) {
        tenantAccess.requireUniversityMatch(req.universityId());
        return ResponseEntity.status(HttpStatus.CREATED).body(
                service.createDepartment(actor.organisationId(auth), actor.userId(auth), corrId(http), req));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public DepartmentResponse updateDepartment(
            @PathVariable UUID id, @Valid @RequestBody UpdateDepartmentRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        UUID orgId = actor.organisationId(auth);
        DepartmentResponse existing = service.getDepartment(orgId, id);
        tenantAccess.requireUniversityMatch(existing.universityId());
        return service.updateDepartment(orgId, id, actor.userId(auth), corrId(http), req);
    }

    @PostMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('SUPER_ADMIN', 'ADMIN', 'PLATFORM_SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'EXAM_CONTROLLER')")
    public DepartmentResponse departmentStatus(
            @PathVariable UUID id, @Valid @RequestBody StatusRequest req,
            JwtAuthenticationToken auth, HttpServletRequest http) {
        UUID orgId = actor.organisationId(auth);
        DepartmentResponse existing = service.getDepartment(orgId, id);
        tenantAccess.requireUniversityMatch(existing.universityId());
        return service.setDepartmentStatus(orgId, id, actor.userId(auth), corrId(http), req.version(), req.status());
    }

    private UUID corrId(HttpServletRequest request) {
        Object attr = request.getAttribute(CorrelationIdFilter.ATTRIBUTE_NAME);
        return attr instanceof UUID id ? id : null;
    }
}
