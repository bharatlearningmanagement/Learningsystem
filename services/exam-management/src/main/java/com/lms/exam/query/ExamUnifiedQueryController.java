package com.lms.exam.query;

import com.lms.exam.application.ActorContext;
import com.lms.exam.application.ApiException;
import com.lms.exam.query.metadata.ResolvedFilterMetadataResponse;
import com.lms.exam.query.model.*;
import com.lms.exam.tenantmanagement.context.TenantAccessValidator;
import com.lms.exam.tenantmanagement.context.TenantContextHolder;
import com.lms.exam.util.AuthRoleUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * Single authoritative REST entry point for Unified Search, Field Filters, Date Range,
 * Count, Pagination, and Export across all exam-management domain resources.
 */
@RestController
@RequestMapping("/api/v1")
public class ExamUnifiedQueryController {

    private static final String EXAM_READ_ROLES = "hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER', 'DEPARTMENT_ADMIN', 'EXAMINER', 'PROCTOR', 'INVIGILATOR', 'EVALUATOR', 'DEPARTMENT', 'CONSULTANT', 'TEAMLEADER')";
    private static final String ACADEMIC_ROLES = "hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER', 'DEPARTMENT_ADMIN', 'DEPARTMENT', 'FACULTY', 'VENDOR', 'EXAMINER', 'EVALUATOR')";
    private static final String PLATFORM_ROLES = "hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN')";
    private static final String PROCTOR_ROLES = "hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER', 'PROCTOR', 'INVIGILATOR')";
    private static final String QB_ROLES = "hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER', 'DEPARTMENT_ADMIN', 'DEPARTMENT', 'FACULTY', 'EXAMINER', 'EVALUATOR')";

    private final ExamUnifiedQueryEngine engine;
    private final ActorContext actor;
    private final TenantAccessValidator tenantAccess;

    public ExamUnifiedQueryController(ExamUnifiedQueryEngine engine, ActorContext actor, TenantAccessValidator tenantAccess) {
        this.engine = engine;
        this.actor = actor;
        this.tenantAccess = tenantAccess;
    }

    // =========================================================================
    // 1. Examinations
    // =========================================================================
    @GetMapping("/exams/metadata") @PreAuthorize(EXAM_READ_ROLES)
    public ResolvedFilterMetadataResponse examsMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_EXAMS, a); }
    @PostMapping("/exams/query") @PreAuthorize(EXAM_READ_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> examsQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_EXAMS, r, a, examScope(a)); }
    @PostMapping("/exams/count") @PreAuthorize(EXAM_READ_ROLES)
    public CountResponse examsCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_EXAMS, r, a, examScope(a)); }
    @PostMapping("/exams/exports") @PreAuthorize(EXAM_READ_ROLES)
    public ResponseEntity<?> examsExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_EXAMS, r, a, examScope(a)); }

    // =========================================================================
    // 2. Exam-scoped: Assignments, Submitted Attempts (Results), Audit Logs
    // =========================================================================
    @GetMapping("/exams/{examId}/assignments/metadata") @PreAuthorize(EXAM_READ_ROLES)
    public ResolvedFilterMetadataResponse examAssignMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_EXAM_ASSIGNMENTS, a); }
    @PostMapping("/exams/{examId}/assignments/query") @PreAuthorize(EXAM_READ_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> examAssignQuery(@PathVariable UUID examId, @RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_EXAM_ASSIGNMENTS, r, a, examChildScope(a, examId, "a.exam_id")); }
    @PostMapping("/exams/{examId}/assignments/count") @PreAuthorize(EXAM_READ_ROLES)
    public CountResponse examAssignCount(@PathVariable UUID examId, @RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_EXAM_ASSIGNMENTS, r, a, examChildScope(a, examId, "a.exam_id")); }
    @PostMapping("/exams/{examId}/assignments/exports") @PreAuthorize(EXAM_READ_ROLES)
    public ResponseEntity<?> examAssignExport(@PathVariable UUID examId, @RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_EXAM_ASSIGNMENTS, r, a, examChildScope(a, examId, "a.exam_id")); }

    @GetMapping("/exams/{examId}/submitted-attempts/metadata") @PreAuthorize(EXAM_READ_ROLES)
    public ResolvedFilterMetadataResponse examResMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_EXAM_SUBMITTED_ATTEMPTS, a); }
    @PostMapping("/exams/{examId}/submitted-attempts/query") @PreAuthorize(EXAM_READ_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> examResQuery(@PathVariable UUID examId, @RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_EXAM_SUBMITTED_ATTEMPTS, r, a, examChildScope(a, examId, "a.exam_id", "a.status = 'SUBMITTED'")); }
    @PostMapping("/exams/{examId}/submitted-attempts/count") @PreAuthorize(EXAM_READ_ROLES)
    public CountResponse examResCount(@PathVariable UUID examId, @RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_EXAM_SUBMITTED_ATTEMPTS, r, a, examChildScope(a, examId, "a.exam_id", "a.status = 'SUBMITTED'")); }
    @PostMapping("/exams/{examId}/submitted-attempts/exports") @PreAuthorize(EXAM_READ_ROLES)
    public ResponseEntity<?> examResExport(@PathVariable UUID examId, @RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_EXAM_SUBMITTED_ATTEMPTS, r, a, examChildScope(a, examId, "a.exam_id", "a.status = 'SUBMITTED'")); }

    @GetMapping("/exams/{examId}/audit-logs/metadata") @PreAuthorize(EXAM_READ_ROLES)
    public ResolvedFilterMetadataResponse examAuditMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_EXAM_AUDIT_LOGS, a); }
    @PostMapping("/exams/{examId}/audit-logs/query") @PreAuthorize(EXAM_READ_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> examAuditQuery(@PathVariable UUID examId, @RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_EXAM_AUDIT_LOGS, r, a, examChildScope(a, examId, "l.exam_id")); }
    @PostMapping("/exams/{examId}/audit-logs/exports") @PreAuthorize(EXAM_READ_ROLES)
    public ResponseEntity<?> examAuditExport(@PathVariable UUID examId, @RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_EXAM_AUDIT_LOGS, r, a, examChildScope(a, examId, "l.exam_id")); }

    // =========================================================================
    // 3. Candidate Portal (Strictly Student-Owned)
    // =========================================================================
    @GetMapping("/candidate/exams/metadata") @PreAuthorize("hasRole('CANDIDATE')")
    public ResolvedFilterMetadataResponse candExamsMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_CANDIDATE_EXAMS, a); }
    @PostMapping("/candidate/exams/query") @PreAuthorize("hasRole('CANDIDATE')")
    public UnifiedQueryResponse<Map<String, Object>> candExamsQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_CANDIDATE_EXAMS, r, a, candidateExamScope(a)); }
    @PostMapping("/candidate/exams/count") @PreAuthorize("hasRole('CANDIDATE')")
    public CountResponse candExamsCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_CANDIDATE_EXAMS, r, a, candidateExamScope(a)); }

    @GetMapping("/candidate/exams/attempts/metadata") @PreAuthorize("hasRole('CANDIDATE')")
    public ResolvedFilterMetadataResponse candAttMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_CANDIDATE_ATTEMPTS, a); }
    @PostMapping("/candidate/exams/attempts/query") @PreAuthorize("hasRole('CANDIDATE')")
    public UnifiedQueryResponse<Map<String, Object>> candAttQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_CANDIDATE_ATTEMPTS, r, a, new Scope(List.of("a.candidate_id = ?", "e.deleted_at IS NULL"), List.of(actor.userId(a)))); }
    @PostMapping("/candidate/exams/attempts/count") @PreAuthorize("hasRole('CANDIDATE')")
    public CountResponse candAttCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_CANDIDATE_ATTEMPTS, r, a, new Scope(List.of("a.candidate_id = ?", "e.deleted_at IS NULL"), List.of(actor.userId(a)))); }

    // =========================================================================
    // 4. Platform Super Admin
    // =========================================================================
    @GetMapping("/platform/tenants/metadata") @PreAuthorize(PLATFORM_ROLES)
    public ResolvedFilterMetadataResponse platTenantsMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_PLATFORM_TENANTS, a); }
    @PostMapping("/platform/tenants/query") @PreAuthorize(PLATFORM_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> platTenantsQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_PLATFORM_TENANTS, r, a, orgScope(a, "u.organisation_id")); }
    @PostMapping("/platform/tenants/count") @PreAuthorize(PLATFORM_ROLES)
    public CountResponse platTenantsCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_PLATFORM_TENANTS, r, a, orgScope(a, "u.organisation_id")); }
    @PostMapping("/platform/tenants/exports") @PreAuthorize(PLATFORM_ROLES)
    public ResponseEntity<?> platTenantsExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_PLATFORM_TENANTS, r, a, orgScope(a, "u.organisation_id")); }

    @GetMapping("/platform/audit-logs/metadata") @PreAuthorize(PLATFORM_ROLES)
    public ResolvedFilterMetadataResponse platAuditsMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_PLATFORM_AUDIT_LOGS, a); }
    @PostMapping("/platform/audit-logs/query") @PreAuthorize(PLATFORM_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> platAuditsQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_PLATFORM_AUDIT_LOGS, r, a, new Scope(List.of(), List.of())); }
    @PostMapping("/platform/audit-logs/count") @PreAuthorize(PLATFORM_ROLES)
    public CountResponse platAuditsCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_PLATFORM_AUDIT_LOGS, r, a, new Scope(List.of(), List.of())); }
    @PostMapping("/platform/audit-logs/exports") @PreAuthorize(PLATFORM_ROLES)
    public ResponseEntity<?> platAuditsExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_PLATFORM_AUDIT_LOGS, r, a, new Scope(List.of(), List.of())); }

    // =========================================================================
    // 5. Academic Masters, Universities, Structure, Subjects, Enrolments, Schemes
    // =========================================================================
    @GetMapping("/academic/universities/metadata") @PreAuthorize(ACADEMIC_ROLES)
    public ResolvedFilterMetadataResponse uniMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_UNIVERSITIES, a); }
    @PostMapping("/academic/universities/query") @PreAuthorize(ACADEMIC_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> uniQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_UNIVERSITIES, r, a, uniTableScope(a)); }
    @PostMapping("/academic/universities/count") @PreAuthorize(ACADEMIC_ROLES)
    public CountResponse uniCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_UNIVERSITIES, r, a, uniTableScope(a)); }
    @PostMapping("/academic/universities/exports") @PreAuthorize(ACADEMIC_ROLES)
    public ResponseEntity<?> uniExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_UNIVERSITIES, r, a, uniTableScope(a)); }

    @GetMapping("/academic/universities/{universityId}/audit-logs/metadata") @PreAuthorize(ACADEMIC_ROLES)
    public ResolvedFilterMetadataResponse uniAuditMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_UNIVERSITY_AUDITS, a); }
    @PostMapping("/academic/universities/{universityId}/audit-logs/query") @PreAuthorize(ACADEMIC_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> uniAuditQuery(@PathVariable UUID universityId, @RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) {
        tenantAccess.requireUniversityMatch(universityId);
        return query(ExamQuerySchemas.RES_UNIVERSITY_AUDITS, r, a, new Scope(List.of("l.organisation_id = ?", "l.university_id = ?"), List.of(actor.organisationId(a), universityId)));
    }
    @PostMapping("/academic/universities/{universityId}/audit-logs/exports") @PreAuthorize(ACADEMIC_ROLES)
    public ResponseEntity<?> uniAuditExport(@PathVariable UUID universityId, @RequestBody ExportRequest r, JwtAuthenticationToken a) {
        tenantAccess.requireUniversityMatch(universityId);
        return export(ExamQuerySchemas.RES_UNIVERSITY_AUDITS, r, a, new Scope(List.of("l.organisation_id = ?", "l.university_id = ?"), List.of(actor.organisationId(a), universityId)));
    }

    @GetMapping("/academic/programme-types/metadata") @PreAuthorize(ACADEMIC_ROLES)
    public ResolvedFilterMetadataResponse ptMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_PROGRAMME_TYPES, a); }
    @PostMapping("/academic/programme-types/query") @PreAuthorize(ACADEMIC_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> ptQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_PROGRAMME_TYPES, r, a, orgScope(a, "pt.organisation_id")); }
    @PostMapping("/academic/programme-types/count") @PreAuthorize(ACADEMIC_ROLES)
    public CountResponse ptCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_PROGRAMME_TYPES, r, a, orgScope(a, "pt.organisation_id")); }
    @PostMapping("/academic/programme-types/exports") @PreAuthorize(ACADEMIC_ROLES)
    public ResponseEntity<?> ptExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_PROGRAMME_TYPES, r, a, orgScope(a, "pt.organisation_id")); }

    @GetMapping("/academic/degrees/metadata") @PreAuthorize(ACADEMIC_ROLES)
    public ResolvedFilterMetadataResponse degMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_DEGREES, a); }
    @PostMapping("/academic/degrees/query") @PreAuthorize(ACADEMIC_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> degQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_DEGREES, r, a, orgScope(a, "dg.organisation_id")); }
    @PostMapping("/academic/degrees/count") @PreAuthorize(ACADEMIC_ROLES)
    public CountResponse degCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_DEGREES, r, a, orgScope(a, "dg.organisation_id")); }
    @PostMapping("/academic/degrees/exports") @PreAuthorize(ACADEMIC_ROLES)
    public ResponseEntity<?> degExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_DEGREES, r, a, orgScope(a, "dg.organisation_id")); }

    @GetMapping("/academic/programmes/metadata") @PreAuthorize(ACADEMIC_ROLES)
    public ResolvedFilterMetadataResponse progMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_PROGRAMMES, a); }
    @PostMapping("/academic/programmes/query") @PreAuthorize(ACADEMIC_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> progQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_PROGRAMMES, r, a, orgScope(a, "p.organisation_id")); }
    @PostMapping("/academic/programmes/count") @PreAuthorize(ACADEMIC_ROLES)
    public CountResponse progCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_PROGRAMMES, r, a, orgScope(a, "p.organisation_id")); }
    @PostMapping("/academic/programmes/exports") @PreAuthorize(ACADEMIC_ROLES)
    public ResponseEntity<?> progExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_PROGRAMMES, r, a, orgScope(a, "p.organisation_id")); }

    @GetMapping("/academic/specialisations/metadata") @PreAuthorize(ACADEMIC_ROLES)
    public ResolvedFilterMetadataResponse specMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_SPECIALISATIONS, a); }
    @PostMapping("/academic/specialisations/query") @PreAuthorize(ACADEMIC_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> specQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_SPECIALISATIONS, r, a, orgScope(a, "sp.organisation_id")); }
    @PostMapping("/academic/specialisations/count") @PreAuthorize(ACADEMIC_ROLES)
    public CountResponse specCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_SPECIALISATIONS, r, a, orgScope(a, "sp.organisation_id")); }
    @PostMapping("/academic/specialisations/exports") @PreAuthorize(ACADEMIC_ROLES)
    public ResponseEntity<?> specExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_SPECIALISATIONS, r, a, orgScope(a, "sp.organisation_id")); }

    @GetMapping("/academic/programme-offerings/metadata") @PreAuthorize(ACADEMIC_ROLES)
    public ResolvedFilterMetadataResponse offMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_PROGRAMME_OFFERINGS, a); }
    @PostMapping("/academic/programme-offerings/query") @PreAuthorize(ACADEMIC_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> offQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_PROGRAMME_OFFERINGS, r, a, orgUniScope(a, "o.organisation_id", "o.university_id")); }
    @PostMapping("/academic/programme-offerings/count") @PreAuthorize(ACADEMIC_ROLES)
    public CountResponse offCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_PROGRAMME_OFFERINGS, r, a, orgUniScope(a, "o.organisation_id", "o.university_id")); }
    @PostMapping("/academic/programme-offerings/exports") @PreAuthorize(ACADEMIC_ROLES)
    public ResponseEntity<?> offExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_PROGRAMME_OFFERINGS, r, a, orgUniScope(a, "o.organisation_id", "o.university_id")); }

    @GetMapping("/academic/structures/metadata") @PreAuthorize(ACADEMIC_ROLES)
    public ResolvedFilterMetadataResponse strMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_STRUCTURES, a); }
    @PostMapping("/academic/structures/query") @PreAuthorize(ACADEMIC_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> strQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_STRUCTURES, r, a, orgUniScope(a, "ps.organisation_id", "o.university_id")); }
    @PostMapping("/academic/structures/count") @PreAuthorize(ACADEMIC_ROLES)
    public CountResponse strCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_STRUCTURES, r, a, orgUniScope(a, "ps.organisation_id", "o.university_id")); }
    @PostMapping("/academic/structures/exports") @PreAuthorize(ACADEMIC_ROLES)
    public ResponseEntity<?> strExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_STRUCTURES, r, a, orgUniScope(a, "ps.organisation_id", "o.university_id")); }

    @GetMapping("/academic/sessions/metadata") @PreAuthorize(ACADEMIC_ROLES)
    public ResolvedFilterMetadataResponse sesMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_SESSIONS, a); }
    @PostMapping("/academic/sessions/query") @PreAuthorize(ACADEMIC_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> sesQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_SESSIONS, r, a, orgUniScope(a, "s.organisation_id", "s.university_id")); }
    @PostMapping("/academic/sessions/count") @PreAuthorize(ACADEMIC_ROLES)
    public CountResponse sesCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_SESSIONS, r, a, orgUniScope(a, "s.organisation_id", "s.university_id")); }
    @PostMapping("/academic/sessions/exports") @PreAuthorize(ACADEMIC_ROLES)
    public ResponseEntity<?> sesExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_SESSIONS, r, a, orgUniScope(a, "s.organisation_id", "s.university_id")); }

    @GetMapping("/academic/subjects/metadata") @PreAuthorize(ACADEMIC_ROLES)
    public ResolvedFilterMetadataResponse subjMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_SUBJECTS, a); }
    @PostMapping("/academic/subjects/query") @PreAuthorize(ACADEMIC_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> subjQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_SUBJECTS, r, a, orgUniScope(a, "s.organisation_id", "s.university_id")); }
    @PostMapping("/academic/subjects/count") @PreAuthorize(ACADEMIC_ROLES)
    public CountResponse subjCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_SUBJECTS, r, a, orgUniScope(a, "s.organisation_id", "s.university_id")); }
    @PostMapping("/academic/subjects/exports") @PreAuthorize(ACADEMIC_ROLES)
    public ResponseEntity<?> subjExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_SUBJECTS, r, a, orgUniScope(a, "s.organisation_id", "s.university_id")); }

    @GetMapping("/academic/programme-subject-mappings/metadata") @PreAuthorize(ACADEMIC_ROLES)
    public ResolvedFilterMetadataResponse psmMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_SUBJECT_MAPPINGS, a); }
    @PostMapping("/academic/programme-subject-mappings/query") @PreAuthorize(ACADEMIC_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> psmQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_SUBJECT_MAPPINGS, r, a, orgUniScope(a, "m.organisation_id", "po.university_id")); }
    @PostMapping("/academic/programme-subject-mappings/count") @PreAuthorize(ACADEMIC_ROLES)
    public CountResponse psmCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_SUBJECT_MAPPINGS, r, a, orgUniScope(a, "m.organisation_id", "po.university_id")); }
    @PostMapping("/academic/programme-subject-mappings/exports") @PreAuthorize(ACADEMIC_ROLES)
    public ResponseEntity<?> psmExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_SUBJECT_MAPPINGS, r, a, orgUniScope(a, "m.organisation_id", "po.university_id")); }

    @GetMapping("/academic/enrolments/metadata") @PreAuthorize(ACADEMIC_ROLES)
    public ResolvedFilterMetadataResponse enrolMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_STUDENT_ENROLMENTS, a); }
    @PostMapping("/academic/enrolments/query") @PreAuthorize(ACADEMIC_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> enrolQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_STUDENT_ENROLMENTS, r, a, orgUniScope(a, "se.organisation_id", "se.university_id")); }
    @PostMapping("/academic/enrolments/count") @PreAuthorize(ACADEMIC_ROLES)
    public CountResponse enrolCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_STUDENT_ENROLMENTS, r, a, orgUniScope(a, "se.organisation_id", "se.university_id")); }
    @PostMapping("/academic/enrolments/exports") @PreAuthorize(ACADEMIC_ROLES)
    public ResponseEntity<?> enrolExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_STUDENT_ENROLMENTS, r, a, orgUniScope(a, "se.organisation_id", "se.university_id")); }

    @GetMapping("/academic/assessment-schemes/metadata") @PreAuthorize(ACADEMIC_ROLES)
    public ResolvedFilterMetadataResponse asMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_ASSESSMENT_SCHEMES, a); }
    @PostMapping("/academic/assessment-schemes/query") @PreAuthorize(ACADEMIC_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> asQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_ASSESSMENT_SCHEMES, r, a, orgUniScope(a, "a.organisation_id", "po.university_id")); }
    @PostMapping("/academic/assessment-schemes/count") @PreAuthorize(ACADEMIC_ROLES)
    public CountResponse asCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_ASSESSMENT_SCHEMES, r, a, orgUniScope(a, "a.organisation_id", "po.university_id")); }
    @PostMapping("/academic/assessment-schemes/exports") @PreAuthorize(ACADEMIC_ROLES)
    public ResponseEntity<?> asExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_ASSESSMENT_SCHEMES, r, a, orgUniScope(a, "a.organisation_id", "po.university_id")); }

    // =========================================================================
    // 6. Question Bank, Blueprints & Approvals
    // =========================================================================
    @GetMapping("/question-bank/versions/metadata") @PreAuthorize(QB_ROLES)
    public ResolvedFilterMetadataResponse qbMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_QUESTION_BANK, a); }
    @PostMapping("/question-bank/versions/query") @PreAuthorize(QB_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> qbQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_QUESTION_BANK, r, a, orgScope(a, "q.organisation_id")); }
    @PostMapping("/question-bank/versions/count") @PreAuthorize(QB_ROLES)
    public CountResponse qbCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_QUESTION_BANK, r, a, orgScope(a, "q.organisation_id")); }
    @PostMapping("/question-bank/versions/exports") @PreAuthorize(QB_ROLES)
    public ResponseEntity<?> qbExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_QUESTION_BANK, r, a, orgScope(a, "q.organisation_id")); }

    @GetMapping("/question-paper-blueprints/metadata") @PreAuthorize(QB_ROLES)
    public ResolvedFilterMetadataResponse bpMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_BLUEPRINTS, a); }
    @PostMapping("/question-paper-blueprints/query") @PreAuthorize(QB_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> bpQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_BLUEPRINTS, r, a, orgUniScope(a, "b.organisation_id", "b.university_id")); }
    @PostMapping("/question-paper-blueprints/count") @PreAuthorize(QB_ROLES)
    public CountResponse bpCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_BLUEPRINTS, r, a, orgUniScope(a, "b.organisation_id", "b.university_id")); }
    @PostMapping("/question-paper-blueprints/exports") @PreAuthorize(QB_ROLES)
    public ResponseEntity<?> bpExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_BLUEPRINTS, r, a, orgUniScope(a, "b.organisation_id", "b.university_id")); }

    @GetMapping("/academic/approvals/metadata") @PreAuthorize(QB_ROLES)
    public ResolvedFilterMetadataResponse appMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_APPROVALS, a); }
    @PostMapping("/academic/approvals/query") @PreAuthorize(QB_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> appQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_APPROVALS, r, a, orgScope(a, "w.organisation_id")); }
    @PostMapping("/academic/approvals/count") @PreAuthorize(QB_ROLES)
    public CountResponse appCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_APPROVALS, r, a, orgScope(a, "w.organisation_id")); }
    @PostMapping("/academic/approvals/exports") @PreAuthorize(QB_ROLES)
    public ResponseEntity<?> appExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_APPROVALS, r, a, orgScope(a, "w.organisation_id")); }

    // =========================================================================
    // 7. Proctoring Management (Incidents, Sessions, Admit Cards, Room Inspections, Recordings, Screenshots, Detections)
    // =========================================================================
    @GetMapping("/proctoring/incidents/metadata") @PreAuthorize(PROCTOR_ROLES)
    public ResolvedFilterMetadataResponse incMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_PROCTOR_INCIDENTS, a); }
    @PostMapping("/proctoring/incidents/query") @PreAuthorize(PROCTOR_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> incQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_PROCTOR_INCIDENTS, r, a, orgUniScope(a, "e.organisation_id", "e.university_id")); }
    @PostMapping("/proctoring/incidents/count") @PreAuthorize(PROCTOR_ROLES)
    public CountResponse incCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_PROCTOR_INCIDENTS, r, a, orgUniScope(a, "e.organisation_id", "e.university_id")); }
    @PostMapping("/proctoring/incidents/exports") @PreAuthorize(PROCTOR_ROLES)
    public ResponseEntity<?> incExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_PROCTOR_INCIDENTS, r, a, orgUniScope(a, "e.organisation_id", "e.university_id")); }

    @GetMapping("/proctoring/monitoring-sessions/metadata") @PreAuthorize(PROCTOR_ROLES)
    public ResolvedFilterMetadataResponse msMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_PROCTOR_SESSIONS, a); }
    @PostMapping("/proctoring/monitoring-sessions/query") @PreAuthorize(PROCTOR_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> msQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_PROCTOR_SESSIONS, r, a, orgUniScope(a, "e.organisation_id", "e.university_id")); }
    @PostMapping("/proctoring/monitoring-sessions/count") @PreAuthorize(PROCTOR_ROLES)
    public CountResponse msCount(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return count(ExamQuerySchemas.RES_PROCTOR_SESSIONS, r, a, orgUniScope(a, "e.organisation_id", "e.university_id")); }
    @PostMapping("/proctoring/monitoring-sessions/exports") @PreAuthorize(PROCTOR_ROLES)
    public ResponseEntity<?> msExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_PROCTOR_SESSIONS, r, a, orgUniScope(a, "e.organisation_id", "e.university_id")); }

    @GetMapping("/proctoring/admit-cards/metadata") @PreAuthorize(PROCTOR_ROLES)
    public ResolvedFilterMetadataResponse acMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_PROCTOR_ADMIT_CARDS, a); }
    @PostMapping("/proctoring/admit-cards/query") @PreAuthorize(PROCTOR_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> acQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_PROCTOR_ADMIT_CARDS, r, a, orgUniScope(a, "e.organisation_id", "e.university_id")); }
    @PostMapping("/proctoring/admit-cards/exports") @PreAuthorize(PROCTOR_ROLES)
    public ResponseEntity<?> acExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_PROCTOR_ADMIT_CARDS, r, a, orgUniScope(a, "e.organisation_id", "e.university_id")); }

    @GetMapping("/proctoring/room-inspections/metadata") @PreAuthorize(PROCTOR_ROLES)
    public ResolvedFilterMetadataResponse riMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_PROCTOR_ROOM_INSPECTIONS, a); }
    @PostMapping("/proctoring/room-inspections/query") @PreAuthorize(PROCTOR_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> riQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_PROCTOR_ROOM_INSPECTIONS, r, a, orgUniScope(a, "e.organisation_id", "e.university_id")); }
    @PostMapping("/proctoring/room-inspections/exports") @PreAuthorize(PROCTOR_ROLES)
    public ResponseEntity<?> riExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_PROCTOR_ROOM_INSPECTIONS, r, a, orgUniScope(a, "e.organisation_id", "e.university_id")); }

    @GetMapping("/proctoring/recordings/metadata") @PreAuthorize(PROCTOR_ROLES)
    public ResolvedFilterMetadataResponse recMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_PROCTOR_RECORDINGS, a); }
    @PostMapping("/proctoring/recordings/query") @PreAuthorize(PROCTOR_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> recQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_PROCTOR_RECORDINGS, r, a, orgUniScope(a, "e.organisation_id", "e.university_id")); }
    @PostMapping("/proctoring/recordings/exports") @PreAuthorize(PROCTOR_ROLES)
    public ResponseEntity<?> recExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_PROCTOR_RECORDINGS, r, a, orgUniScope(a, "e.organisation_id", "e.university_id")); }

    @GetMapping("/proctoring/screenshots/metadata") @PreAuthorize(PROCTOR_ROLES)
    public ResolvedFilterMetadataResponse ssMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_PROCTOR_SCREENSHOTS, a); }
    @PostMapping("/proctoring/screenshots/query") @PreAuthorize(PROCTOR_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> ssQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_PROCTOR_SCREENSHOTS, r, a, orgUniScope(a, "e.organisation_id", "e.university_id")); }
    @PostMapping("/proctoring/screenshots/exports") @PreAuthorize(PROCTOR_ROLES)
    public ResponseEntity<?> ssExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_PROCTOR_SCREENSHOTS, r, a, orgUniScope(a, "e.organisation_id", "e.university_id")); }

    @GetMapping("/proctoring/activity-detections/metadata") @PreAuthorize(PROCTOR_ROLES)
    public ResolvedFilterMetadataResponse adMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_PROCTOR_DETECTIONS, a); }
    @PostMapping("/proctoring/activity-detections/query") @PreAuthorize(PROCTOR_ROLES)
    public UnifiedQueryResponse<Map<String, Object>> adQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_PROCTOR_DETECTIONS, r, a, orgUniScope(a, "e.organisation_id", "e.university_id")); }
    @PostMapping("/proctoring/activity-detections/exports") @PreAuthorize(PROCTOR_ROLES)
    public ResponseEntity<?> adExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_PROCTOR_DETECTIONS, r, a, orgUniScope(a, "e.organisation_id", "e.university_id")); }

    // =========================================================================
    // 8. Legacy Enrollments (Student & Admin)
    // =========================================================================
    @GetMapping("/enrollments/me/metadata") @PreAuthorize("hasRole('CANDIDATE')")
    public ResolvedFilterMetadataResponse legMeMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_LEGACY_ENROLLMENTS_ME, a); }
    @PostMapping("/enrollments/me/query") @PreAuthorize("hasRole('CANDIDATE')")
    public UnifiedQueryResponse<Map<String, Object>> legMeQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_LEGACY_ENROLLMENTS_ME, r, a, new Scope(List.of("se.student_id = ?"), List.of(actor.userId(a)))); }

    @GetMapping("/admin/enrollments/pending/metadata") @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER')")
    public ResolvedFilterMetadataResponse legPenMeta(JwtAuthenticationToken a) { return meta(ExamQuerySchemas.RES_LEGACY_ENROLLMENTS_PENDING, a); }
    @PostMapping("/admin/enrollments/pending/query") @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER')")
    public UnifiedQueryResponse<Map<String, Object>> legPenQuery(@RequestBody(required = false) UnifiedQueryRequest r, JwtAuthenticationToken a) { return query(ExamQuerySchemas.RES_LEGACY_ENROLLMENTS_PENDING, r, a, orgUniScope(a, "se.organisation_id", "se.university_id")); }
    @PostMapping("/admin/enrollments/pending/exports") @PreAuthorize("hasAnyRole('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN', 'MULTI_UNIVERSITY_ADMIN', 'UNIVERSITY_ADMIN', 'ADMIN', 'EXAM_CONTROLLER')")
    public ResponseEntity<?> legPenExport(@RequestBody ExportRequest r, JwtAuthenticationToken a) { return export(ExamQuerySchemas.RES_LEGACY_ENROLLMENTS_PENDING, r, a, orgUniScope(a, "se.organisation_id", "se.university_id")); }

    // =========================================================================
    // Shared Helpers
    // =========================================================================
    private record Scope(List<String> clauses, List<Object> params) {}

    private ResolvedFilterMetadataResponse meta(String res, JwtAuthenticationToken auth) {
        return engine.metadata(res, callerRoles(auth), AuthRoleUtils.isAdministrator(auth));
    }

    private UnifiedQueryResponse<Map<String, Object>> query(String res, UnifiedQueryRequest req, JwtAuthenticationToken auth, Scope scope) {
        return engine.query(res, req, callerRoles(auth), scope.clauses(), scope.params());
    }

    private CountResponse count(String res, UnifiedQueryRequest req, JwtAuthenticationToken auth, Scope scope) {
        return engine.count(res, req, callerRoles(auth), scope.clauses(), scope.params());
    }

    private ResponseEntity<?> export(String res, ExportRequest req, JwtAuthenticationToken auth, Scope scope) {
        var outcome = engine.executeExport(
                res, req, actor.organisationId(auth), TenantContextHolder.currentUniversityId(),
                actor.userId(auth), primaryRole(auth), callerRoles(auth),
                AuthRoleUtils.isAdministrator(auth), scope.clauses(), scope.params()
        );
        if (outcome.async()) {
            return ResponseEntity.accepted().body(outcome.job());
        }
        var file = outcome.syncResult();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + file.fileName().replace("\"", "_") + "\"")
                .header(HttpHeaders.CONTENT_TYPE, file.contentType())
                .header("X-Export-Query-Digest", file.queryDigest())
                .header("X-Export-Record-Count", String.valueOf(file.recordCount()))
                .body(file.content());
    }

    private Scope orgScope(JwtAuthenticationToken auth, String orgCol) {
        return new Scope(List.of(orgCol + " = ?"), List.of(actor.organisationId(auth)));
    }

    private Scope orgUniScope(JwtAuthenticationToken auth, String orgCol, String uniCol) {
        List<String> clauses = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        clauses.add(orgCol + " = ?");
        params.add(actor.organisationId(auth));
        UUID uniId = TenantContextHolder.currentUniversityId();
        if (uniId != null) {
            clauses.add(uniCol + " = ?");
            params.add(uniId);
        }
        return new Scope(clauses, params);
    }

    private Scope uniTableScope(JwtAuthenticationToken auth) {
        List<String> clauses = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        clauses.add("u.organisation_id = ?");
        params.add(actor.organisationId(auth));
        var roles = callerRoles(auth);
        boolean global = roles.contains("PLATFORM_SUPER_ADMIN") || roles.contains("SUPER_ADMIN") || roles.contains("MULTI_UNIVERSITY_ADMIN");
        UUID uniId = TenantContextHolder.currentUniversityId();
        if (!global && uniId != null) {
            clauses.add("u.id = ?");
            params.add(uniId);
        }
        return new Scope(clauses, params);
    }

    private Scope examScope(JwtAuthenticationToken auth) {
        List<String> clauses = new ArrayList<>();
        List<Object> params = new ArrayList<>();
        clauses.add("e.deleted_at IS NULL");
        clauses.add("e.organisation_id = ?");
        params.add(actor.organisationId(auth));
        UUID uniId = TenantContextHolder.currentUniversityId();
        if (uniId != null) {
            clauses.add("e.university_id = ?");
            params.add(uniId);
        }
        if (!AuthRoleUtils.isAdministrator(auth) && !AuthRoleUtils.hasAnyAuthority(auth, Set.of("ROLE_PROCTOR", "ROLE_INVIGILATOR"))) {
            UUID uid = actor.userId(auth);
            clauses.add("(e.created_by = ? OR EXISTS (SELECT 1 FROM exam_examiner_delegations d2 WHERE d2.exam_id = e.id AND d2.examiner_id = ?))");
            params.add(uid);
            params.add(uid);
        }
        return new Scope(clauses, params);
    }

    private Scope examChildScope(JwtAuthenticationToken auth, UUID examId, String examCol, String... extra) {
        if (examId == null) throw ApiException.badRequest("examId is required");
        Scope base = examScope(auth);
        List<String> clauses = new ArrayList<>(base.clauses());
        List<Object> params = new ArrayList<>(base.params());
        clauses.add(examCol + " = ?");
        params.add(examId);
        clauses.addAll(Arrays.asList(extra));
        return new Scope(clauses, params);
    }

    private Scope candidateExamScope(JwtAuthenticationToken auth) {
        return new Scope(
                List.of("a.candidate_id = ?", "a.assignment_status = 'ASSIGNED'", "e.status = 'PUBLISHED'", "e.deleted_at IS NULL"),
                List.of(actor.userId(auth))
        );
    }

    private static Set<String> callerRoles(JwtAuthenticationToken auth) {
        Set<String> roles = new LinkedHashSet<>();
        for (GrantedAuthority ga : auth.getAuthorities()) {
            String a = ga.getAuthority();
            if (a != null && a.startsWith("ROLE_")) roles.add(a.substring(5));
        }
        String claim = auth.getToken().getClaimAsString("role");
        if (claim != null && !claim.isBlank()) {
            roles.add(claim.trim().toUpperCase().replaceFirst("^ROLE_", ""));
        }
        return roles;
    }

    private static String primaryRole(JwtAuthenticationToken auth) {
        String claim = auth.getToken().getClaimAsString("role");
        if (claim != null && !claim.isBlank()) {
            return claim.trim().toUpperCase().replaceFirst("^ROLE_", "");
        }
        return callerRoles(auth).stream().findFirst().orElse("USER");
    }
}
