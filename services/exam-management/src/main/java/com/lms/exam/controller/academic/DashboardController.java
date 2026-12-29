package com.lms.exam.controller.academic;

import com.lms.exam.application.ActorContext;
import com.lms.exam.service.academic.WorkflowReadinessService;
import com.lms.exam.tenantmanagement.context.TenantContextHolder;
import io.swagger.v3.oas.annotations.Operation;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/dashboard")
@PreAuthorize("isAuthenticated()")
public class DashboardController {
    private final JdbcTemplate jdbc;
    private final ActorContext actor;
    private final WorkflowReadinessService readinessService;

    public DashboardController(JdbcTemplate jdbc, ActorContext actor) {
        this(jdbc, actor, new WorkflowReadinessService(jdbc));
    }

    @org.springframework.beans.factory.annotation.Autowired
    public DashboardController(JdbcTemplate jdbc, ActorContext actor, WorkflowReadinessService readinessService) {
        this.jdbc = jdbc;
        this.actor = actor;
        this.readinessService = readinessService;
    }

    @GetMapping("/readiness/university")
    @Operation(summary = "Return university academic & configuration readiness checklist")
    public WorkflowReadinessService.ReadinessResult universityReadiness(JwtAuthenticationToken auth) {
        return readinessService.evaluateUniversityReadiness(
                actor.organisationId(auth), TenantContextHolder.currentUniversityId());
    }

    @GetMapping("/readiness/examinations/{examId}")
    @Operation(summary = "Return examination publication readiness checklist")
    public WorkflowReadinessService.ReadinessResult examReadiness(
            @PathVariable UUID examId, JwtAuthenticationToken auth) {
        return readinessService.evaluateExaminationReadiness(actor.organisationId(auth), examId);
    }

    public record NextAction(
            String actionCode,
            String title,
            String description,
            String priority,
            int priorityRank,
            String resourceType,
            String actionRoute,
            boolean enabled,
            List<String> blockingReasons) {
    }

    @GetMapping("/summary")
    @Operation(summary = "Return tenant-scoped live dashboard counts derived from PostgreSQL")
    public Map<String, Object> summary(JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        UUID uniId = TenantContextHolder.currentUniversityId();
        Map<String, Object> out = new LinkedHashMap<>();

        out.put("role", extractPrimaryRole(auth));
        out.put("universityId", uniId);
        out.put("draftExams", count("SELECT COUNT(*) FROM examinations WHERE organisation_id = ? AND status = 'DRAFT' AND (CAST(? AS UUID) IS NULL OR university_id = CAST(? AS UUID))", orgId, uniId, uniId));
        out.put("publishedExams", count("SELECT COUNT(*) FROM examinations WHERE organisation_id = ? AND status = 'PUBLISHED' AND (CAST(? AS UUID) IS NULL OR university_id = CAST(? AS UUID))", orgId, uniId, uniId));
        out.put("pendingApprovals", count("SELECT COUNT(*) FROM approval_workflows WHERE organisation_id = ? AND status IN ('PENDING', 'IN_REVIEW')", orgId));
        out.put("departments", count("SELECT COUNT(*) FROM academic_departments WHERE organisation_id = ? AND status = 'ACTIVE' AND (CAST(? AS UUID) IS NULL OR university_id = CAST(? AS UUID))", orgId, uniId, uniId));
        out.put("subjects", count("SELECT COUNT(*) FROM subjects WHERE organisation_id = ? AND status = 'ACTIVE' AND (CAST(? AS UUID) IS NULL OR university_id = CAST(? AS UUID))", orgId, uniId, uniId));
        out.put("draftQuestions", count("SELECT COUNT(*) FROM question_bank_versions WHERE organisation_id = ? AND status = 'DRAFT'", orgId));
        out.put("publishedQuestions", count("SELECT COUNT(*) FROM question_bank_versions WHERE organisation_id = ? AND status = 'PUBLISHED'", orgId));
        out.put("blueprintsPending", count("SELECT COUNT(*) FROM question_paper_blueprints WHERE organisation_id = ? AND status = 'DRAFT' AND (CAST(? AS UUID) IS NULL OR university_id = CAST(? AS UUID))", orgId, uniId, uniId));
        return out;
    }

    @GetMapping("/actions")
    @Operation(summary = "Intelligent Next-Action Engine returning prioritised, role-scoped tasks")
    public List<NextAction> nextActions(JwtAuthenticationToken auth) {
        UUID orgId = actor.organisationId(auth);
        UUID uniId = TenantContextHolder.currentUniversityId();
        String role = extractPrimaryRole(auth);
        List<NextAction> actions = new ArrayList<>();

        long pendingApprovals = count("SELECT COUNT(*) FROM approval_workflows WHERE organisation_id = ? AND status IN ('PENDING', 'IN_REVIEW')", orgId);
        long draftExams = count("SELECT COUNT(*) FROM examinations WHERE organisation_id = ? AND status = 'DRAFT' AND (CAST(? AS UUID) IS NULL OR university_id = CAST(? AS UUID))", orgId, uniId, uniId);
        long draftQuestions = count("SELECT COUNT(*) FROM question_bank_versions WHERE organisation_id = ? AND status = 'DRAFT'", orgId);
        long draftBlueprints = count("SELECT COUNT(*) FROM question_paper_blueprints WHERE organisation_id = ? AND status = 'DRAFT' AND (CAST(? AS UUID) IS NULL OR university_id = CAST(? AS UUID))", orgId, uniId, uniId);
        long activeDepts = count("SELECT COUNT(*) FROM academic_departments WHERE organisation_id = ? AND status = 'ACTIVE' AND (CAST(? AS UUID) IS NULL OR university_id = CAST(? AS UUID))", orgId, uniId, uniId);
        long activeSubjects = count("SELECT COUNT(*) FROM subjects WHERE organisation_id = ? AND status = 'ACTIVE' AND (CAST(? AS UUID) IS NULL OR university_id = CAST(? AS UUID))", orgId, uniId, uniId);

        if ("CANDIDATE".equals(role) || "STUDENT".equals(role)) {
            actions.add(new NextAction(
                    "VIEW_MY_EXAMS",
                    "View My Examinations",
                    "Check upcoming and available examinations, review consent policies, and begin pre-exam checks.",
                    "HIGH", 1, "EXAMINATION", "/student/examinations", true, List.of()));
            return actions;
        }

        if ("PROCTOR".equals(role) || "INVIGILATOR".equals(role)) {
            actions.add(new NextAction(
                    "MONITOR_LIVE_EXAMS",
                    "Monitor Assigned Examinations",
                    "Open live monitoring sessions, inspect alerts, and review candidate verification status.",
                    "HIGH", 1, "PROCTORING", "/admin", true, List.of()));
            return actions;
        }

        String routePrefix = ("DEPARTMENT".equals(role) || "DEPARTMENT_ADMIN".equals(role) || "FACULTY".equals(role))
                ? "/department" : "/admin";

        if (pendingApprovals > 0 && isApproverRole(role)) {
            actions.add(new NextAction(
                    "REVIEW_PENDING_APPROVALS",
                    "Review Pending Approvals (" + pendingApprovals + ")",
                    pendingApprovals + " workflow request(s) are awaiting independent review and approval.",
                    "HIGH", 1, "APPROVAL", routePrefix + "/approvals", true, List.of()));
        }

        if (draftBlueprints > 0 && isExamAdminRole(role)) {
            actions.add(new NextAction(
                    "APPROVE_BLUEPRINTS",
                    "Review Draft Blueprints (" + draftBlueprints + ")",
                    draftBlueprints + " blueprint(s) need independent approval before Question Papers can use them.",
                    "HIGH", 2, "BLUEPRINT", "/admin/blueprints", true, List.of()));
        }

        if (draftExams > 0 && isExamAdminRole(role)) {
            actions.add(new NextAction(
                    "COMPLETE_DRAFT_EXAMS",
                    "Complete Draft Examinations (" + draftExams + ")",
                    draftExams + " examination(s) are still in DRAFT. Complete sections, papers, schedule, and validate.",
                    "MEDIUM", 3, "EXAMINATION", routePrefix, true, List.of()));
        }

        if (activeDepts == 0 && isConfigAdminRole(role)) {
            actions.add(new NextAction(
                    "CONFIGURE_DEPARTMENTS",
                    "Configure Departments",
                    "No active departments exist yet for this university.",
                    "HIGH", 2, "DEPARTMENT", routePrefix + "/departments", true,
                    List.of("At least one active department is required for academic offerings.")));
        }

        if (activeSubjects == 0 && isConfigAdminRole(role)) {
            actions.add(new NextAction(
                    "CONFIGURE_SUBJECTS",
                    "Configure Subjects",
                    "No active subjects are configured for this university.",
                    "MEDIUM", 4, "SUBJECT", "/admin/subjects", true,
                    List.of("Subject mappings are required before creating blueprints or exams.")));
        }

        if (draftQuestions > 0) {
            actions.add(new NextAction(
                    "REVIEW_DRAFT_QUESTIONS",
                    "Publish or Finalise Draft Questions (" + draftQuestions + ")",
                    draftQuestions + " draft question version(s) are ready for review and publication.",
                    "MEDIUM", 5, "QUESTION", routePrefix + "/question-bank", true, List.of()));
        }

        actions.sort(Comparator.comparingInt(NextAction::priorityRank));
        return actions;
    }

    private long count(String sql, Object... args) {
        try {
            Long value = jdbc.queryForObject(sql, Long.class, args);
            return value == null ? 0L : value;
        } catch (Exception ignored) {
            return 0L;
        }
    }

    private String extractPrimaryRole(JwtAuthenticationToken auth) {
        String claimRole = auth.getToken().getClaimAsString("role");
        if (claimRole != null && !claimRole.isBlank()) {
            return claimRole.trim().toUpperCase().replaceFirst("^ROLE_", "");
        }
        return auth.getAuthorities().stream()
                .map(org.springframework.security.core.GrantedAuthority::getAuthority)
                .filter(a -> a.startsWith("ROLE_"))
                .map(a -> a.replaceFirst("^ROLE_", ""))
                .findFirst()
                .orElse("USER");
    }

    private boolean isApproverRole(String role) {
        return switch (role) {
            case "PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN",
                 "UNIVERSITY_ADMIN", "ADMIN", "EXAM_CONTROLLER", "DEPARTMENT_ADMIN" -> true;
            default -> false;
        };
    }

    private boolean isExamAdminRole(String role) {
        return switch (role) {
            case "PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN",
                 "UNIVERSITY_ADMIN", "ADMIN", "EXAM_CONTROLLER" -> true;
            default -> false;
        };
    }

    private boolean isConfigAdminRole(String role) {
        return switch (role) {
            case "PLATFORM_SUPER_ADMIN", "SUPER_ADMIN", "MULTI_UNIVERSITY_ADMIN",
                 "UNIVERSITY_ADMIN", "ADMIN" -> true;
            default -> false;
        };
    }
}
