package com.lms.exam.query;

import com.lms.exam.config.DomainConfigurationProperties;
import com.lms.exam.query.metadata.DropdownSource;
import com.lms.exam.query.metadata.FieldMetadata;
import com.lms.exam.query.metadata.ResourceQuerySchema;
import com.lms.exam.query.model.ExportFormat;
import com.lms.exam.query.model.FilterDataType;
import com.lms.exam.query.model.SortDirection;
import com.lms.exam.query.sql.ColumnMapping;
import com.lms.exam.query.sql.SqlValueType;
import org.springframework.stereotype.Component;

import java.util.*;

@Component
public class ExamQuerySchemas {

    public static final String RES_EXAMS = "exams";
    public static final String RES_EXAM_ASSIGNMENTS = "exam-assignments";
    public static final String RES_EXAM_SUBMITTED_ATTEMPTS = "exam-submitted-attempts";
    public static final String RES_EXAM_AUDIT_LOGS = "exam-audit-logs";
    public static final String RES_CANDIDATE_EXAMS = "candidate-exams";
    public static final String RES_CANDIDATE_ATTEMPTS = "candidate-attempts";
    public static final String RES_PLATFORM_TENANTS = "platform-tenants";
    public static final String RES_PLATFORM_AUDIT_LOGS = "platform-audit-logs";
    public static final String RES_UNIVERSITIES = "universities";
    public static final String RES_UNIVERSITY_AUDITS = "university-audits";
    public static final String RES_PROGRAMME_TYPES = "academic-programme-types";
    public static final String RES_DEGREES = "academic-degrees";
    public static final String RES_PROGRAMMES = "academic-programmes";
    public static final String RES_SPECIALISATIONS = "academic-specialisations";
    public static final String RES_PROGRAMME_OFFERINGS = "academic-programme-offerings";
    public static final String RES_STRUCTURES = "academic-structures";
    public static final String RES_SESSIONS = "academic-sessions";
    public static final String RES_SUBJECTS = "academic-subjects";
    public static final String RES_SUBJECT_MAPPINGS = "academic-programme-subject-mappings";
    public static final String RES_STUDENT_ENROLMENTS = "student-enrolments";
    public static final String RES_ASSESSMENT_SCHEMES = "assessment-schemes";
    public static final String RES_QUESTION_BANK = "question-bank-versions";
    public static final String RES_BLUEPRINTS = "question-paper-blueprints";
    public static final String RES_APPROVALS = "academic-approvals";
    public static final String RES_PROCTOR_INCIDENTS = "proctoring-incidents";
    public static final String RES_PROCTOR_SESSIONS = "proctoring-monitoring-sessions";
    public static final String RES_PROCTOR_ADMIT_CARDS = "proctoring-admit-cards";
    public static final String RES_PROCTOR_ROOM_INSPECTIONS = "proctoring-room-inspections";
    public static final String RES_PROCTOR_RECORDINGS = "proctoring-recordings";
    public static final String RES_PROCTOR_SCREENSHOTS = "proctoring-screenshots";
    public static final String RES_PROCTOR_DETECTIONS = "proctoring-activity-detections";
    public static final String RES_LEGACY_ENROLLMENTS_ME = "legacy-enrollments-me";
    public static final String RES_LEGACY_ENROLLMENTS_PENDING = "legacy-enrollments-pending";

    public record ResourceDefinition(
            ResourceQuerySchema schema,
            Map<String, ColumnMapping> columns,
            String baseSelectSql,
            String baseFromSql,
            String pkExpression
    ) {}

    private static final Set<ExportFormat> ALL_FORMATS = Set.of(ExportFormat.CSV, ExportFormat.XLSX, ExportFormat.PDF);
    private final Map<String, ResourceDefinition> definitions;

    public ExamQuerySchemas() {
        DomainConfigurationProperties cfg = DomainConfigurationProperties.current();
        List<String> examStatuses = new ArrayList<>(cfg.allowedValues(DomainConfigurationProperties.EXAM_STATUS));
        List<String> examTypes = new ArrayList<>(cfg.allowedValues(DomainConfigurationProperties.EXAM_TYPE));
        List<String> examModes = new ArrayList<>(cfg.allowedValues(DomainConfigurationProperties.EXAM_MODE));
        List<String> assignmentStatuses = new ArrayList<>(cfg.allowedValues(DomainConfigurationProperties.ASSIGNMENT_STATUS));
        List<String> attemptStatuses = new ArrayList<>(cfg.allowedValues(DomainConfigurationProperties.ATTEMPT_STATUS));
        List<String> gradingStatuses = new ArrayList<>(cfg.allowedValues(DomainConfigurationProperties.GRADING_STATUS));
        List<String> uniTypes = new ArrayList<>(cfg.allowedValues(DomainConfigurationProperties.UNIVERSITY_TYPE));
        List<String> uniStatuses = new ArrayList<>(cfg.allowedValues(DomainConfigurationProperties.UNIVERSITY_STATUS));
        List<String> tenantStatuses = new ArrayList<>(cfg.allowedValues(DomainConfigurationProperties.TENANT_STATUS));
        List<String> academicStatuses = new ArrayList<>(cfg.allowedValues(DomainConfigurationProperties.ACADEMIC_STATUS));
        List<String> degreeLevels = new ArrayList<>(cfg.allowedValues(DomainConfigurationProperties.DEGREE_LEVEL));
        List<String> academicPatterns = new ArrayList<>(cfg.allowedValues(DomainConfigurationProperties.ACADEMIC_PATTERN));
        List<String> subjectTypes = new ArrayList<>(cfg.allowedValues(DomainConfigurationProperties.SUBJECT_TYPE));
        List<String> enrolStatuses = new ArrayList<>(cfg.allowedValues(DomainConfigurationProperties.STUDENT_ENROLMENT_STATUS));
        List<String> difficulties = new ArrayList<>(cfg.allowedValues(DomainConfigurationProperties.QUESTION_DIFFICULTY));
        List<String> questionTypes = new ArrayList<>(cfg.allowedValues(DomainConfigurationProperties.QUESTION_TYPE));
        List<String> planCodes = new ArrayList<>(cfg.allowedValues(DomainConfigurationProperties.SUBSCRIPTION_PLAN_CODE));

        Map<String, ResourceDefinition> map = new LinkedHashMap<>();

        // 1. Examinations
        map.put(RES_EXAMS, def(
                RES_EXAMS, "Examinations", "createdAt", SortDirection.DESC,
                List.of(
                        txt("examName", "Examination Name", true),
                        txt("examCode", "Examination Code", true),
                        ref("universityId", "University", new DropdownSource("/api/v1/academic/universities", "id", "name", null, null)),
                        txt("universityName", "University Name", true),
                        ref("departmentId", "Department", new DropdownSource("/api/v1/academic/departments", "id", "name", "universityId", "universityId")),
                        txt("departmentName", "Department Name", true),
                        ref("programmeOfferingId", "Programme Offering", new DropdownSource("/api/v1/academic/programme-offerings", "id", "programmeName", "departmentId", "departmentId")),
                        ref("programmeId", "Programme", new DropdownSource("/api/v1/academic/programmes", "id", "name", "departmentId", "departmentId")),
                        txt("programmeName", "Programme Name", true),
                        ref("semesterId", "Semester", null),
                        txt("semesterName", "Semester", false),
                        ref("categoryId", "Category", new DropdownSource("/api/v1/exam-categories", "id", "name", null, null)),
                        txt("categoryName", "Category Name", true),
                        enm("type", "Examination Type", examTypes),
                        enm("mode", "Examination Mode", examModes),
                        enm("status", "Examination Status", examStatuses),
                        num("durationMinutes", "Duration (min)"),
                        num("passingMarks", "Passing Marks"),
                        num("maximumMarks", "Maximum Marks"),
                        ref("createdBy", "Created By", null),
                        ref("submittedBy", "Submitted By", null),
                        ref("reviewedBy", "Reviewed By", null),
                        ref("approvedBy", "Approved By", null),
                        dt("scheduledStartAt", "Scheduled Start"),
                        dt("publishedAt", "Published Date"),
                        dt("resultsPublishedAt", "Results Published Date"),
                        dt("createdAt", "Created Date"),
                        dt("updatedAt", "Updated Date")
                ),
                colMap(
                        col("examName", "e.exam_name", SqlValueType.TEXT),
                        col("examCode", "e.exam_code", SqlValueType.TEXT),
                        col("universityId", "e.university_id", SqlValueType.UUID),
                        col("universityName", "u.name", SqlValueType.TEXT),
                        col("departmentId", "e.department_id", SqlValueType.UUID),
                        col("departmentName", "d.name", SqlValueType.TEXT),
                        col("programmeOfferingId", "e.programme_offering_id", SqlValueType.UUID),
                        col("programmeId", "po.programme_id", SqlValueType.UUID),
                        col("programmeName", "pr.name", SqlValueType.TEXT),
                        col("semesterId", "e.semester_id", SqlValueType.UUID),
                        col("semesterName", "sem.semester_name", SqlValueType.TEXT),
                        col("categoryId", "e.category_id", SqlValueType.UUID),
                        col("categoryName", "c.category_name", SqlValueType.TEXT),
                        col("type", "e.exam_type", SqlValueType.TEXT),
                        col("mode", "e.exam_mode", SqlValueType.TEXT),
                        col("status", "e.status", SqlValueType.TEXT),
                        col("durationMinutes", "e.duration_minutes", SqlValueType.INTEGER),
                        col("passingMarks", "e.passing_marks", SqlValueType.DECIMAL),
                        col("maximumMarks", "e.maximum_marks", SqlValueType.DECIMAL),
                        col("createdBy", "e.created_by", SqlValueType.UUID),
                        col("submittedBy", "e.submitted_by", SqlValueType.UUID),
                        col("reviewedBy", "e.reviewed_by", SqlValueType.UUID),
                        col("approvedBy", "e.approved_by", SqlValueType.UUID),
                        col("scheduledStartAt", "tf.scheduled_start_at", SqlValueType.TIMESTAMPTZ),
                        col("publishedAt", "e.published_at", SqlValueType.TIMESTAMPTZ),
                        col("resultsPublishedAt", "e.results_published_at", SqlValueType.TIMESTAMPTZ),
                        col("createdAt", "e.created_at", SqlValueType.TIMESTAMPTZ),
                        col("updatedAt", "e.updated_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT e.id, e.organisation_id AS "organisationId", e.university_id AS "universityId", u.name AS "universityName",
                       e.department_id AS "departmentId", d.name AS "departmentName",
                       e.programme_offering_id AS "programmeOfferingId", po.programme_id AS "programmeId", pr.name AS "programmeName",
                       e.semester_id AS "semesterId", sem.semester_name AS "semesterName",
                       e.category_id AS "categoryId", c.category_name AS "categoryName",
                       e.exam_code AS "code", e.exam_code AS "examCode", e.exam_name AS "name", e.exam_name AS "examName",
                       e.description, e.exam_type AS "type", e.exam_mode AS "mode", e.status,
                       e.duration_minutes AS "durationMinutes", e.passing_marks AS "passingMarks",
                       e.passing_percentage AS "passingPercentage", e.maximum_marks AS "maximumMarks",
                       e.created_by AS "createdBy", e.submitted_by AS "submittedBy", e.reviewed_by AS "reviewedBy",
                       e.approved_by AS "approvedBy", e.published_by AS "publishedBy",
                       tf.scheduled_start_at AS "scheduledStartAt", e.published_at AS "publishedAt",
                       e.results_published_at AS "resultsPublishedAt",
                       e.created_at AS "createdAt", e.updated_at AS "updatedAt", e.version
                """,
                """
                FROM examinations e
                LEFT JOIN exam_categories c ON c.id = e.category_id
                LEFT JOIN universities u ON u.id = e.university_id
                LEFT JOIN academic_departments d ON d.id = e.department_id
                LEFT JOIN programme_offerings po ON po.id = e.programme_offering_id
                LEFT JOIN programmes pr ON pr.id = po.programme_id
                LEFT JOIN semesters sem ON sem.id = e.semester_id
                LEFT JOIN exam_timeframes tf ON tf.exam_id = e.id
                """,
                "e.id"
        ));

        // 2. Exam Assignments
        map.put(RES_EXAM_ASSIGNMENTS, def(
                RES_EXAM_ASSIGNMENTS, "Exam Assignments", "assignedAt", SortDirection.DESC,
                List.of(
                        ref("candidateId", "Candidate", null),
                        enm("status", "Assignment Status", assignmentStatuses),
                        num("maxAttempts", "Max Attempts"),
                        ref("assignedBy", "Assigned By", null),
                        dt("assignedAt", "Assigned Date")
                ),
                Map.of(
                        "candidateId", col("candidateId", "a.candidate_id", SqlValueType.UUID),
                        "status", col("status", "a.assignment_status", SqlValueType.TEXT),
                        "maxAttempts", col("maxAttempts", "a.max_attempts", SqlValueType.INTEGER),
                        "assignedBy", col("assignedBy", "a.assigned_by", SqlValueType.UUID),
                        "assignedAt", col("assignedAt", "a.assigned_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT a.id, a.exam_id AS "examId", a.candidate_id AS "candidateId",
                       a.assignment_status AS "status", a.max_attempts AS "maxAttempts",
                       a.assigned_by AS "assignedBy", a.assigned_at AS "assignedAt"
                """,
                "FROM exam_assignments a JOIN examinations e ON e.id = a.exam_id",
                "a.id"
        ));

        // 3. Exam Submitted Attempts / Results
        map.put(RES_EXAM_SUBMITTED_ATTEMPTS, def(
                RES_EXAM_SUBMITTED_ATTEMPTS, "Submitted Attempts & Results", "submittedAt", SortDirection.DESC,
                List.of(
                        ref("candidateId", "Candidate", null),
                        num("attemptNumber", "Attempt #"),
                        enm("gradingStatus", "Grading Status", gradingStatuses),
                        num("score", "Score"),
                        num("maximumScore", "Maximum Score"),
                        dt("startedAt", "Started At"),
                        dt("submittedAt", "Submitted At"),
                        dt("deadlineAt", "Deadline At")
                ),
                Map.of(
                        "candidateId", col("candidateId", "a.candidate_id", SqlValueType.UUID),
                        "attemptNumber", col("attemptNumber", "a.attempt_number", SqlValueType.INTEGER),
                        "gradingStatus", col("gradingStatus", "a.grading_status", SqlValueType.TEXT),
                        "score", col("score", "a.score", SqlValueType.DECIMAL),
                        "maximumScore", col("maximumScore", "a.maximum_score", SqlValueType.DECIMAL),
                        "startedAt", col("startedAt", "a.started_at", SqlValueType.TIMESTAMPTZ),
                        "submittedAt", col("submittedAt", "a.submitted_at", SqlValueType.TIMESTAMPTZ),
                        "deadlineAt", col("deadlineAt", "a.deadline_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT a.id AS "attemptId", a.id, a.exam_id AS "examId", a.candidate_id AS "candidateId",
                       a.attempt_number AS "attemptNumber", a.status, a.grading_status AS "gradingStatus",
                       a.score, a.maximum_score AS "maximumScore",
                       CASE WHEN a.score IS NOT NULL AND a.score >= e.passing_marks THEN 'PASS'
                            WHEN a.score IS NOT NULL THEN 'FAIL' ELSE NULL END AS "outcome",
                       a.started_at AS "startedAt", a.submitted_at AS "submittedAt", a.deadline_at AS "deadlineAt"
                """,
                "FROM exam_attempts a JOIN examinations e ON e.id = a.exam_id",
                "a.id"
        ));

        // 4. Exam Audit Logs
        map.put(RES_EXAM_AUDIT_LOGS, def(
                RES_EXAM_AUDIT_LOGS, "Exam Audit Logs", "createdAt", SortDirection.DESC,
                List.of(
                        txt("action", "Action", true),
                        ref("performedBy", "Performed By", null),
                        dt("createdAt", "Occurred Date")
                ),
                Map.of(
                        "action", col("action", "l.action", SqlValueType.TEXT),
                        "performedBy", col("performedBy", "l.performed_by", SqlValueType.UUID),
                        "createdAt", col("createdAt", "l.created_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT l.id, l.exam_id AS "examId", l.action, l.performed_by AS "performedBy",
                       l.correlation_id AS "correlationId", l.created_at AS "createdAt"
                """,
                "FROM exam_audit_logs l JOIN examinations e ON e.id = l.exam_id",
                "l.id"
        ));

        // 5. Candidate Exams
        map.put(RES_CANDIDATE_EXAMS, def(
                RES_CANDIDATE_EXAMS, "My Assigned Examinations", "assignedAt", SortDirection.DESC,
                List.of(
                        txt("examName", "Examination Name", true),
                        txt("examCode", "Examination Code", true),
                        enm("type", "Type", examTypes),
                        enm("mode", "Mode", examModes),
                        txt("categoryName", "Category", true),
                        num("durationMinutes", "Duration (min)"),
                        num("maxAttempts", "Max Attempts"),
                        dt("assignedAt", "Assigned Date"),
                        dt("publishedAt", "Published Date")
                ),
                Map.of(
                        "examName", col("examName", "e.exam_name", SqlValueType.TEXT),
                        "examCode", col("examCode", "e.exam_code", SqlValueType.TEXT),
                        "type", col("type", "e.exam_type", SqlValueType.TEXT),
                        "mode", col("mode", "e.exam_mode", SqlValueType.TEXT),
                        "categoryName", col("categoryName", "c.category_name", SqlValueType.TEXT),
                        "durationMinutes", col("durationMinutes", "e.duration_minutes", SqlValueType.INTEGER),
                        "maxAttempts", col("maxAttempts", "a.max_attempts", SqlValueType.INTEGER),
                        "assignedAt", col("assignedAt", "a.assigned_at", SqlValueType.TIMESTAMPTZ),
                        "publishedAt", col("publishedAt", "e.published_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT a.id AS "assignmentId", a.id, e.id AS "examId", e.exam_code AS "code", e.exam_code AS "examCode",
                       e.exam_name AS "name", e.exam_name AS "examName", e.description,
                       e.exam_type AS "type", e.exam_mode AS "mode", c.category_name AS "categoryName",
                       e.duration_minutes AS "durationMinutes", e.passing_marks AS "passingMarks",
                       a.max_attempts AS "maxAttempts", a.assigned_at AS "assignedAt", e.published_at AS "publishedAt"
                """,
                "FROM exam_assignments a JOIN examinations e ON e.id = a.exam_id LEFT JOIN exam_categories c ON c.id = e.category_id",
                "a.id"
        ));

        // 6. Candidate Attempts
        map.put(RES_CANDIDATE_ATTEMPTS, def(
                RES_CANDIDATE_ATTEMPTS, "My Exam Attempts", "startedAt", SortDirection.DESC,
                List.of(
                        txt("examName", "Examination Name", true),
                        txt("examCode", "Examination Code", true),
                        num("attemptNumber", "Attempt #"),
                        enm("status", "Attempt Status", attemptStatuses),
                        enm("gradingStatus", "Grading Status", gradingStatuses),
                        num("score", "Score"),
                        num("maximumScore", "Maximum Score"),
                        dt("startedAt", "Started Date"),
                        dt("submittedAt", "Submitted Date")
                ),
                Map.of(
                        "examName", col("examName", "e.exam_name", SqlValueType.TEXT),
                        "examCode", col("examCode", "e.exam_code", SqlValueType.TEXT),
                        "attemptNumber", col("attemptNumber", "a.attempt_number", SqlValueType.INTEGER),
                        "status", col("status", "a.status", SqlValueType.TEXT),
                        "gradingStatus", col("gradingStatus", "a.grading_status", SqlValueType.TEXT),
                        "score", col("score", "a.score", SqlValueType.DECIMAL),
                        "maximumScore", col("maximumScore", "a.maximum_score", SqlValueType.DECIMAL),
                        "startedAt", col("startedAt", "a.started_at", SqlValueType.TIMESTAMPTZ),
                        "submittedAt", col("submittedAt", "a.submitted_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT a.id AS "attemptId", a.id, a.exam_id AS "examId", e.exam_name AS "examName",
                       e.exam_code AS "examCode", a.attempt_number AS "attemptNumber",
                       a.status, a.grading_status AS "gradingStatus", a.score, a.maximum_score AS "maximumScore",
                       a.started_at AS "startedAt", a.submitted_at AS "submittedAt", a.deadline_at AS "deadlineAt"
                """,
                "FROM exam_attempts a JOIN examinations e ON e.id = a.exam_id",
                "a.id"
        ));

        // 7. Platform Tenants
        map.put(RES_PLATFORM_TENANTS, def(
                RES_PLATFORM_TENANTS, "Platform Universities & Tenants", "createdAt", SortDirection.DESC,
                List.of(
                        txt("name", "University Name", true),
                        txt("code", "University Code", true),
                        txt("shortName", "Short Name", true),
                        txt("tenantKey", "Tenant Key", true),
                        enm("universityType", "University Type", uniTypes),
                        enm("status", "Status", tenantStatuses),
                        enm("planCode", "Plan Code", planCodes),
                        txt("country", "Country", true),
                        txt("state", "State", true),
                        bool("isDefault", "Default"),
                        ref("createdBy", "Created By", null),
                        dt("createdAt", "Created Date"),
                        dt("updatedAt", "Updated Date"),
                        dt("activatedAt", "Activated Date"),
                        dt("suspendedAt", "Suspended Date")
                ),
                colMap(
                        col("name", "u.name", SqlValueType.TEXT),
                        col("code", "u.code", SqlValueType.TEXT),
                        col("shortName", "u.short_name", SqlValueType.TEXT),
                        col("tenantKey", "u.tenant_key", SqlValueType.TEXT),
                        col("universityType", "u.university_type", SqlValueType.TEXT),
                        col("status", "u.status", SqlValueType.TEXT),
                        col("planCode", "sp.code", SqlValueType.TEXT),
                        col("country", "u.country", SqlValueType.TEXT),
                        col("state", "u.state", SqlValueType.TEXT),
                        col("isDefault", "u.is_default", SqlValueType.BOOLEAN),
                        col("createdBy", "u.created_by", SqlValueType.UUID),
                        col("createdAt", "u.created_at", SqlValueType.TIMESTAMPTZ),
                        col("updatedAt", "u.updated_at", SqlValueType.TIMESTAMPTZ),
                        col("activatedAt", "u.activated_at", SqlValueType.TIMESTAMPTZ),
                        col("suspendedAt", "u.suspended_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT u.id, u.code, u.name, u.short_name AS "shortName", u.tenant_key AS "tenantKey",
                       u.university_type AS "universityType", u.status, sp.code AS "planCode",
                       u.country, u.state, u.is_default AS "isDefault", u.created_by AS "createdBy",
                       u.created_at AS "createdAt", u.updated_at AS "updatedAt",
                       u.activated_at AS "activatedAt", u.suspended_at AS "suspendedAt"
                """,
                """
                FROM universities u
                LEFT JOIN university_subscriptions us ON us.university_id = u.id
                LEFT JOIN subscription_plans sp ON sp.id = us.plan_id
                """,
                "u.id"
        ));

        // 8. Platform Audit Logs
        map.put(RES_PLATFORM_AUDIT_LOGS, def(
                RES_PLATFORM_AUDIT_LOGS, "Platform Security Audit Logs", "occurredAt", SortDirection.DESC,
                List.of(
                        txt("eventType", "Event Type", true),
                        txt("resourceType", "Resource Type", true),
                        enm("outcome", "Outcome", List.of("ALLOWED", "DENIED", "ERROR")),
                        ref("universityId", "University", new DropdownSource("/api/v1/platform/tenants", "id", "name", null, null)),
                        txt("universityName", "University Name", true),
                        ref("actorId", "Actor User", null),
                        txt("reason", "Reason", true),
                        dt("occurredAt", "Occurred Date")
                ),
                Map.of(
                        "eventType", col("eventType", "l.event_type", SqlValueType.TEXT),
                        "resourceType", col("resourceType", "l.resource_type", SqlValueType.TEXT),
                        "outcome", col("outcome", "l.outcome", SqlValueType.TEXT),
                        "universityId", col("universityId", "l.university_id", SqlValueType.UUID),
                        "universityName", col("universityName", "u.name", SqlValueType.TEXT),
                        "actorId", col("actorId", "l.actor_id", SqlValueType.UUID),
                        "reason", col("reason", "l.reason", SqlValueType.TEXT),
                        "occurredAt", col("occurredAt", "l.occurred_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT l.id, l.actor_id AS "actorId", l.university_id AS "universityId", u.name AS "universityName",
                       l.event_type AS "eventType", l.resource_type AS "resourceType",
                       l.resource_id AS "resourceId", l.outcome, l.reason, l.occurred_at AS "occurredAt"
                """,
                "FROM tenant_security_audit_logs l LEFT JOIN universities u ON u.id = l.university_id",
                "l.id"
        ));

        // 9. Universities (UniversityMasterPage)
        map.put(RES_UNIVERSITIES, def(
                RES_UNIVERSITIES, "Universities Master", "name", SortDirection.ASC,
                List.of(
                        txt("name", "University Name", true),
                        txt("code", "University Code", true),
                        txt("shortName", "Short Name", true),
                        enm("universityType", "University Type", uniTypes),
                        enm("status", "Status", uniStatuses),
                        txt("accreditationGrade", "Accreditation Grade", true),
                        txt("city", "City", true),
                        txt("state", "State", true),
                        txt("country", "Country", true),
                        txt("timezone", "Timezone", false),
                        bool("isDefault", "Default"),
                        ref("createdBy", "Created By", null),
                        dt("createdAt", "Created Date"),
                        dt("updatedAt", "Updated Date")
                ),
                colMap(
                        col("name", "u.name", SqlValueType.TEXT),
                        col("code", "u.code", SqlValueType.TEXT),
                        col("shortName", "u.short_name", SqlValueType.TEXT),
                        col("universityType", "u.university_type", SqlValueType.TEXT),
                        col("status", "u.status", SqlValueType.TEXT),
                        col("accreditationGrade", "u.accreditation_grade", SqlValueType.TEXT),
                        col("city", "u.city", SqlValueType.TEXT),
                        col("state", "u.state", SqlValueType.TEXT),
                        col("country", "u.country", SqlValueType.TEXT),
                        col("timezone", "u.timezone", SqlValueType.TEXT),
                        col("isDefault", "u.is_default", SqlValueType.BOOLEAN),
                        col("createdBy", "u.created_by", SqlValueType.UUID),
                        col("createdAt", "u.created_at", SqlValueType.TIMESTAMPTZ),
                        col("updatedAt", "u.updated_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT u.id, u.code, u.name, u.short_name AS "shortName", u.legal_name AS "legalName",
                       u.university_type AS "universityType", u.established_year AS "establishedYear",
                       u.accreditation_body AS "accreditationBody", u.accreditation_grade AS "accreditationGrade",
                       u.city, u.state, u.country, u.timezone, u.is_default AS "isDefault", u.status,
                       u.created_by AS "createdBy", u.created_at AS "createdAt", u.updated_at AS "updatedAt", u.version
                """,
                "FROM universities u",
                "u.id"
        ));

        // 10. University Audit Logs
        map.put(RES_UNIVERSITY_AUDITS, def(
                RES_UNIVERSITY_AUDITS, "University Audit Logs", "occurredAt", SortDirection.DESC,
                List.of(
                        txt("action", "Action", true),
                        ref("actorId", "Actor", null),
                        dt("occurredAt", "Occurred Date")
                ),
                Map.of(
                        "action", col("action", "l.action", SqlValueType.TEXT),
                        "actorId", col("actorId", "l.actor_id", SqlValueType.UUID),
                        "occurredAt", col("occurredAt", "l.occurred_at", SqlValueType.TIMESTAMPTZ)
                ),
                "SELECT l.id, l.university_id AS \"universityId\", l.actor_id AS \"actorId\", l.action, l.occurred_at AS \"occurredAt\"",
                "FROM university_audit_logs l",
                "l.id"
        ));

        // 11. Programme Types
        map.put(RES_PROGRAMME_TYPES, def(
                RES_PROGRAMME_TYPES, "Programme Types", "name", SortDirection.ASC,
                List.of(
                        txt("code", "Code", true),
                        txt("name", "Name", true),
                        bool("isIntegrated", "Integrated"),
                        enm("status", "Status", academicStatuses),
                        dt("createdAt", "Created Date"),
                        dt("updatedAt", "Updated Date")
                ),
                Map.of(
                        "code", col("code", "pt.code", SqlValueType.TEXT),
                        "name", col("name", "pt.name", SqlValueType.TEXT),
                        "isIntegrated", col("isIntegrated", "pt.is_integrated", SqlValueType.BOOLEAN),
                        "status", col("status", "pt.status", SqlValueType.TEXT),
                        "createdAt", col("createdAt", "pt.created_at", SqlValueType.TIMESTAMPTZ),
                        "updatedAt", col("updatedAt", "pt.updated_at", SqlValueType.TIMESTAMPTZ)
                ),
                "SELECT pt.id, pt.code, pt.name, pt.description, pt.is_integrated AS \"isIntegrated\", pt.status, pt.created_at AS \"createdAt\", pt.updated_at AS \"updatedAt\", pt.version",
                "FROM programme_types pt",
                "pt.id"
        ));

        // 12. Degrees
        map.put(RES_DEGREES, def(
                RES_DEGREES, "Degrees", "name", SortDirection.ASC,
                List.of(
                        txt("code", "Code", true),
                        txt("name", "Name", true),
                        enm("degreeLevel", "Degree Level", degreeLevels),
                        enm("status", "Status", academicStatuses),
                        dt("createdAt", "Created Date"),
                        dt("updatedAt", "Updated Date")
                ),
                Map.of(
                        "code", col("code", "dg.code", SqlValueType.TEXT),
                        "name", col("name", "dg.name", SqlValueType.TEXT),
                        "degreeLevel", col("degreeLevel", "dg.degree_level", SqlValueType.TEXT),
                        "status", col("status", "dg.status", SqlValueType.TEXT),
                        "createdAt", col("createdAt", "dg.created_at", SqlValueType.TIMESTAMPTZ),
                        "updatedAt", col("updatedAt", "dg.updated_at", SqlValueType.TIMESTAMPTZ)
                ),
                "SELECT dg.id, dg.code, dg.name, dg.degree_level AS \"degreeLevel\", dg.description, dg.status, dg.created_at AS \"createdAt\", dg.updated_at AS \"updatedAt\", dg.version",
                "FROM degrees dg",
                "dg.id"
        ));

        // 13. Programmes
        map.put(RES_PROGRAMMES, def(
                RES_PROGRAMMES, "Programmes", "name", SortDirection.ASC,
                List.of(
                        txt("code", "Code", true),
                        txt("name", "Programme Name", true),
                        ref("degreeId", "Degree", new DropdownSource("/api/v1/academic/degrees", "id", "name", null, null)),
                        txt("degreeName", "Degree Name", true),
                        enm("degreeLevel", "Degree Level", degreeLevels),
                        ref("programmeTypeId", "Programme Type", new DropdownSource("/api/v1/academic/programme-types", "id", "name", null, null)),
                        txt("programmeTypeName", "Programme Type Name", true),
                        enm("status", "Status", academicStatuses),
                        dt("createdAt", "Created Date"),
                        dt("updatedAt", "Updated Date")
                ),
                Map.of(
                        "code", col("code", "p.code", SqlValueType.TEXT),
                        "name", col("name", "p.name", SqlValueType.TEXT),
                        "degreeId", col("degreeId", "p.degree_id", SqlValueType.UUID),
                        "degreeName", col("degreeName", "d.name", SqlValueType.TEXT),
                        "degreeLevel", col("degreeLevel", "d.degree_level", SqlValueType.TEXT),
                        "programmeTypeId", col("programmeTypeId", "p.programme_type_id", SqlValueType.UUID),
                        "programmeTypeName", col("programmeTypeName", "pt.name", SqlValueType.TEXT),
                        "status", col("status", "p.status", SqlValueType.TEXT),
                        "createdAt", col("createdAt", "p.created_at", SqlValueType.TIMESTAMPTZ),
                        "updatedAt", col("updatedAt", "p.updated_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT p.id, p.code, p.name, p.description, p.degree_id AS "degreeId", d.name AS "degreeName",
                       d.degree_level AS "degreeLevel", p.programme_type_id AS "programmeTypeId",
                       pt.name AS "programmeTypeName", p.status, p.created_at AS "createdAt", p.updated_at AS "updatedAt", p.version
                """,
                "FROM programmes p JOIN degrees d ON d.id = p.degree_id JOIN programme_types pt ON pt.id = p.programme_type_id",
                "p.id"
        ));

        // 14. Specialisations
        map.put(RES_SPECIALISATIONS, def(
                RES_SPECIALISATIONS, "Specialisations", "name", SortDirection.ASC,
                List.of(
                        txt("code", "Code", true),
                        txt("name", "Name", true),
                        enm("status", "Status", academicStatuses),
                        dt("createdAt", "Created Date"),
                        dt("updatedAt", "Updated Date")
                ),
                Map.of(
                        "code", col("code", "sp.code", SqlValueType.TEXT),
                        "name", col("name", "sp.name", SqlValueType.TEXT),
                        "status", col("status", "sp.status", SqlValueType.TEXT),
                        "createdAt", col("createdAt", "sp.created_at", SqlValueType.TIMESTAMPTZ),
                        "updatedAt", col("updatedAt", "sp.updated_at", SqlValueType.TIMESTAMPTZ)
                ),
                "SELECT sp.id, sp.code, sp.name, sp.description, sp.status, sp.created_at AS \"createdAt\", sp.updated_at AS \"updatedAt\", sp.version",
                "FROM specialisations sp",
                "sp.id"
        ));

        // 15. Programme Offerings
        map.put(RES_PROGRAMME_OFFERINGS, def(
                RES_PROGRAMME_OFFERINGS, "Programme Offerings", "createdAt", SortDirection.DESC,
                List.of(
                        ref("universityId", "University", new DropdownSource("/api/v1/academic/universities", "id", "name", null, null)),
                        txt("universityName", "University Name", true),
                        ref("departmentId", "Department", new DropdownSource("/api/v1/academic/departments", "id", "name", "universityId", "universityId")),
                        txt("departmentName", "Department Name", true),
                        ref("programmeId", "Programme", new DropdownSource("/api/v1/academic/programmes", "id", "name", null, null)),
                        txt("programmeName", "Programme Name", true),
                        ref("specialisationId", "Specialisation", new DropdownSource("/api/v1/academic/specialisations", "id", "name", null, null)),
                        txt("specialisationName", "Specialisation Name", true),
                        enm("status", "Status", academicStatuses),
                        date("effectiveFrom", "Effective From"),
                        date("effectiveTo", "Effective To"),
                        dt("createdAt", "Created Date"),
                        dt("updatedAt", "Updated Date")
                ),
                colMap(
                        col("universityId", "o.university_id", SqlValueType.UUID),
                        col("universityName", "u.name", SqlValueType.TEXT),
                        col("departmentId", "o.department_id", SqlValueType.UUID),
                        col("departmentName", "d.name", SqlValueType.TEXT),
                        col("programmeId", "o.programme_id", SqlValueType.UUID),
                        col("programmeName", "p.name", SqlValueType.TEXT),
                        col("specialisationId", "o.specialisation_id", SqlValueType.UUID),
                        col("specialisationName", "s.name", SqlValueType.TEXT),
                        col("status", "o.status", SqlValueType.TEXT),
                        col("effectiveFrom", "o.effective_from", SqlValueType.LOCAL_DATE),
                        col("effectiveTo", "o.effective_to", SqlValueType.LOCAL_DATE),
                        col("createdAt", "o.created_at", SqlValueType.TIMESTAMPTZ),
                        col("updatedAt", "o.updated_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT o.id, o.university_id AS "universityId", u.name AS "universityName",
                       o.department_id AS "departmentId", d.name AS "departmentName",
                       o.programme_id AS "programmeId", p.name AS "programmeName",
                       o.specialisation_id AS "specialisationId", s.name AS "specialisationName",
                       o.effective_from AS "effectiveFrom", o.effective_to AS "effectiveTo",
                       o.status, o.created_at AS "createdAt", o.updated_at AS "updatedAt", o.version
                """,
                """
                FROM programme_offerings o
                JOIN universities u ON u.id = o.university_id
                JOIN academic_departments d ON d.id = o.department_id
                JOIN programmes p ON p.id = o.programme_id
                LEFT JOIN specialisations s ON s.id = o.specialisation_id
                """,
                "o.id"
        ));

        // 16. Academic Structures
        map.put(RES_STRUCTURES, def(
                RES_STRUCTURES, "Programme Structures", "createdAt", SortDirection.DESC,
                List.of(
                        ref("universityId", "University", new DropdownSource("/api/v1/academic/universities", "id", "name", null, null)),
                        txt("universityName", "University Name", true),
                        ref("departmentId", "Department", new DropdownSource("/api/v1/academic/departments", "id", "name", "universityId", "universityId")),
                        txt("departmentName", "Department Name", true),
                        ref("programmeOfferingId", "Programme Offering", null),
                        txt("programmeName", "Programme Name", true),
                        txt("specialisationName", "Specialisation", true),
                        num("structureVersion", "Version"),
                        num("totalDurationYears", "Duration (Years)"),
                        num("totalSemesters", "Total Semesters"),
                        enm("academicPattern", "Pattern", academicPatterns),
                        enm("status", "Status", academicStatuses),
                        date("effectiveFrom", "Effective From"),
                        date("effectiveTo", "Effective To"),
                        dt("createdAt", "Created Date")
                ),
                colMap(
                        col("universityId", "o.university_id", SqlValueType.UUID),
                        col("universityName", "u.name", SqlValueType.TEXT),
                        col("departmentId", "o.department_id", SqlValueType.UUID),
                        col("departmentName", "d.name", SqlValueType.TEXT),
                        col("programmeOfferingId", "ps.programme_offering_id", SqlValueType.UUID),
                        col("programmeName", "p.name", SqlValueType.TEXT),
                        col("specialisationName", "s.name", SqlValueType.TEXT),
                        col("structureVersion", "ps.structure_version", SqlValueType.INTEGER),
                        col("totalDurationYears", "ps.total_duration_years", SqlValueType.INTEGER),
                        col("totalSemesters", "ps.total_semesters", SqlValueType.INTEGER),
                        col("academicPattern", "ps.academic_pattern", SqlValueType.TEXT),
                        col("status", "ps.status", SqlValueType.TEXT),
                        col("effectiveFrom", "ps.effective_from", SqlValueType.LOCAL_DATE),
                        col("effectiveTo", "ps.effective_to", SqlValueType.LOCAL_DATE),
                        col("createdAt", "ps.created_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT ps.id, ps.programme_offering_id AS "programmeOfferingId",
                       o.university_id AS "universityId", u.name AS "universityName",
                       o.department_id AS "departmentId", d.name AS "departmentName",
                       p.name AS "programmeName", s.name AS "specialisationName",
                       ps.structure_version AS "structureVersion",
                       ps.total_duration_years AS "totalDurationYears",
                       ps.total_semesters AS "totalSemesters",
                       ps.academic_pattern AS "academicPattern",
                       ps.effective_from AS "effectiveFrom", ps.effective_to AS "effectiveTo",
                       ps.status, ps.created_at AS "createdAt", ps.updated_at AS "updatedAt", ps.version
                """,
                """
                FROM programme_structures ps
                JOIN programme_offerings o ON o.id = ps.programme_offering_id
                JOIN universities u ON u.id = o.university_id
                JOIN academic_departments d ON d.id = o.department_id
                JOIN programmes p ON p.id = o.programme_id
                LEFT JOIN specialisations s ON s.id = o.specialisation_id
                """,
                "ps.id"
        ));

        // 17. Academic Sessions
        map.put(RES_SESSIONS, def(
                RES_SESSIONS, "Academic Sessions", "startDate", SortDirection.ASC,
                List.of(
                        ref("universityId", "University", new DropdownSource("/api/v1/academic/universities", "id", "name", null, null)),
                        txt("universityName", "University Name", true),
                        txt("sessionCode", "Session Code", true),
                        txt("sessionName", "Session Name", true),
                        date("startDate", "Start Date"),
                        date("endDate", "End Date"),
                        bool("isCurrent", "Current Session"),
                        enm("status", "Status", academicStatuses),
                        dt("createdAt", "Created Date")
                ),
                Map.of(
                        "universityId", col("universityId", "s.university_id", SqlValueType.UUID),
                        "universityName", col("universityName", "u.name", SqlValueType.TEXT),
                        "sessionCode", col("sessionCode", "s.session_code", SqlValueType.TEXT),
                        "sessionName", col("sessionName", "s.session_name", SqlValueType.TEXT),
                        "startDate", col("startDate", "s.start_date", SqlValueType.LOCAL_DATE),
                        "endDate", col("endDate", "s.end_date", SqlValueType.LOCAL_DATE),
                        "isCurrent", col("isCurrent", "s.is_current", SqlValueType.BOOLEAN),
                        "status", col("status", "s.status", SqlValueType.TEXT),
                        "createdAt", col("createdAt", "s.created_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT s.id, s.university_id AS "universityId", u.name AS "universityName",
                       s.session_code AS "sessionCode", s.session_name AS "sessionName",
                       s.start_date AS "startDate", s.end_date AS "endDate",
                       s.is_current AS "isCurrent", s.status,
                       s.created_at AS "createdAt", s.updated_at AS "updatedAt", s.version
                """,
                "FROM academic_sessions s LEFT JOIN universities u ON u.id = s.university_id",
                "s.id"
        ));

        // 18. Subjects
        map.put(RES_SUBJECTS, def(
                RES_SUBJECTS, "Subject Master", "subjectName", SortDirection.ASC,
                List.of(
                        ref("universityId", "University", new DropdownSource("/api/v1/academic/universities", "id", "name", null, null)),
                        txt("universityName", "University Name", true),
                        txt("subjectCode", "Subject Code", true),
                        txt("subjectName", "Subject Name", true),
                        enm("subjectType", "Subject Type", subjectTypes),
                        num("defaultCredits", "Default Credits"),
                        enm("status", "Status", academicStatuses),
                        dt("createdAt", "Created Date")
                ),
                Map.of(
                        "universityId", col("universityId", "s.university_id", SqlValueType.UUID),
                        "universityName", col("universityName", "u.name", SqlValueType.TEXT),
                        "subjectCode", col("subjectCode", "s.subject_code", SqlValueType.TEXT),
                        "subjectName", col("subjectName", "s.subject_name", SqlValueType.TEXT),
                        "subjectType", col("subjectType", "s.subject_type", SqlValueType.TEXT),
                        "defaultCredits", col("defaultCredits", "s.default_credits", SqlValueType.DECIMAL),
                        "status", col("status", "s.status", SqlValueType.TEXT),
                        "createdAt", col("createdAt", "s.created_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT s.id, s.university_id AS "universityId", u.name AS "universityName",
                       s.subject_code AS "subjectCode", s.subject_name AS "subjectName",
                       s.description, s.subject_type AS "subjectType",
                       s.default_credits AS "defaultCredits", s.status,
                       s.created_at AS "createdAt", s.updated_at AS "updatedAt", s.version
                """,
                "FROM subjects s LEFT JOIN universities u ON u.id = s.university_id",
                "s.id"
        ));

        // 19. Programme Subject Mappings
        map.put(RES_SUBJECT_MAPPINGS, def(
                RES_SUBJECT_MAPPINGS, "Programme-Subject Mappings", "subjectName", SortDirection.ASC,
                List.of(
                        ref("universityId", "University", new DropdownSource("/api/v1/academic/universities", "id", "name", null, null)),
                        ref("programmeStructureId", "Structure", null),
                        txt("programmeName", "Programme", true),
                        ref("semesterId", "Semester", null),
                        txt("semesterName", "Semester", true),
                        num("academicYearNumber", "Academic Year"),
                        ref("subjectId", "Subject", new DropdownSource("/api/v1/academic/subjects", "id", "subjectName", "universityId", "universityId")),
                        txt("subjectName", "Subject Name", true),
                        txt("effectiveSubjectCode", "Subject Code", true),
                        num("credits", "Credits"),
                        bool("isMandatory", "Mandatory"),
                        enm("status", "Status", academicStatuses),
                        date("effectiveFrom", "Effective From"),
                        dt("createdAt", "Created Date")
                ),
                colMap(
                        col("universityId", "po.university_id", SqlValueType.UUID),
                        col("programmeStructureId", "m.programme_structure_id", SqlValueType.UUID),
                        col("programmeName", "pr.name", SqlValueType.TEXT),
                        col("semesterId", "m.semester_id", SqlValueType.UUID),
                        col("semesterName", "sem.semester_name", SqlValueType.TEXT),
                        col("academicYearNumber", "sem.academic_year_number", SqlValueType.INTEGER),
                        col("subjectId", "m.subject_id", SqlValueType.UUID),
                        col("subjectName", "sub.subject_name", SqlValueType.TEXT),
                        col("effectiveSubjectCode", "COALESCE(m.subject_code_override, sub.subject_code)", SqlValueType.TEXT),
                        col("credits", "m.credits", SqlValueType.DECIMAL),
                        col("isMandatory", "m.is_mandatory", SqlValueType.BOOLEAN),
                        col("status", "m.status", SqlValueType.TEXT),
                        col("effectiveFrom", "m.effective_from", SqlValueType.LOCAL_DATE),
                        col("createdAt", "m.created_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT m.id, po.university_id AS "universityId", m.programme_structure_id AS "programmeStructureId",
                       pr.name AS "programmeName", ps.structure_version AS "structureVersion",
                       m.semester_id AS "semesterId", sem.semester_name AS "semesterName",
                       sem.academic_year_number AS "academicYearNumber",
                       ph.phase_name AS "phaseName", m.subject_id AS "subjectId",
                       sub.subject_name AS "subjectName",
                       COALESCE(m.subject_code_override, sub.subject_code) AS "effectiveSubjectCode",
                       sub.subject_type AS "subjectType",
                       m.credits, m.is_mandatory AS "isMandatory", m.status,
                       m.effective_from AS "effectiveFrom", m.effective_to AS "effectiveTo",
                       m.created_at AS "createdAt", m.updated_at AS "updatedAt", m.version
                """,
                """
                FROM programme_subject_mappings m
                JOIN subjects sub ON sub.id = m.subject_id
                JOIN programme_structures ps ON ps.id = m.programme_structure_id
                JOIN programme_offerings po ON po.id = ps.programme_offering_id
                JOIN programmes pr ON pr.id = po.programme_id
                JOIN semesters sem ON sem.id = m.semester_id
                LEFT JOIN programme_phases ph ON ph.id = sem.phase_id
                """,
                "m.id"
        ));

        // 20. Student Enrolments
        map.put(RES_STUDENT_ENROLMENTS, def(
                RES_STUDENT_ENROLMENTS, "Student Enrolments", "createdAt", SortDirection.DESC,
                List.of(
                        txt("enrolmentCode", "Enrollment Number", true),
                        ref("studentId", "Student", null),
                        txt("admissionRef", "Admission Ref", true),
                        ref("universityId", "University", new DropdownSource("/api/v1/academic/universities", "id", "name", null, null)),
                        txt("universityName", "University Name", true),
                        ref("departmentId", "Department", new DropdownSource("/api/v1/academic/departments", "id", "name", "universityId", "universityId")),
                        txt("departmentName", "Department Name", true),
                        ref("programmeId", "Programme", new DropdownSource("/api/v1/academic/programmes", "id", "name", null, null)),
                        txt("programmeName", "Programme Name", true),
                        ref("admissionSessionId", "Academic Session", new DropdownSource("/api/v1/academic/sessions", "id", "sessionCode", "universityId", "universityId")),
                        txt("admissionSessionCode", "Session Code", true),
                        ref("currentSemesterId", "Semester", null),
                        txt("currentSemesterName", "Semester", true),
                        num("currentAcademicYear", "Academic Year"),
                        num("backlogCount", "Backlog Count"),
                        enm("enrolmentStatus", "Enrollment Status", enrolStatuses),
                        date("admissionDate", "Enrollment Date"),
                        date("expectedCompletionDate", "Expected Completion Date"),
                        dt("createdAt", "Created Date"),
                        dt("updatedAt", "Updated Date")
                ),
                colMap(
                        col("enrolmentCode", "se.enrolment_code", SqlValueType.TEXT),
                        col("studentId", "se.student_id", SqlValueType.UUID),
                        col("admissionRef", "se.admission_ref", SqlValueType.TEXT),
                        col("universityId", "se.university_id", SqlValueType.UUID),
                        col("universityName", "u.name", SqlValueType.TEXT),
                        col("departmentId", "po.department_id", SqlValueType.UUID),
                        col("departmentName", "d.name", SqlValueType.TEXT),
                        col("programmeId", "po.programme_id", SqlValueType.UUID),
                        col("programmeName", "pr.name", SqlValueType.TEXT),
                        col("admissionSessionId", "se.admission_session_id", SqlValueType.UUID),
                        col("admissionSessionCode", "acs.session_code", SqlValueType.TEXT),
                        col("currentSemesterId", "se.current_semester_id", SqlValueType.UUID),
                        col("currentSemesterName", "sem.semester_name", SqlValueType.TEXT),
                        col("currentAcademicYear", "se.current_academic_year", SqlValueType.INTEGER),
                        col("backlogCount", "se.backlog_count", SqlValueType.INTEGER),
                        col("enrolmentStatus", "se.enrolment_status", SqlValueType.TEXT),
                        col("admissionDate", "se.admission_date", SqlValueType.LOCAL_DATE),
                        col("expectedCompletionDate", "se.expected_completion_date", SqlValueType.LOCAL_DATE),
                        col("createdAt", "se.created_at", SqlValueType.TIMESTAMPTZ),
                        col("updatedAt", "se.updated_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT se.id, se.student_id AS "studentId", se.enrolment_code AS "enrolmentCode",
                       se.admission_ref AS "admissionRef",
                       se.university_id AS "universityId", u.name AS "universityName",
                       po.department_id AS "departmentId", d.name AS "departmentName",
                       po.programme_id AS "programmeId", pr.name AS "programmeName",
                       sp.name AS "specialisationName",
                       se.programme_offering_id AS "programmeOfferingId",
                       se.programme_structure_id AS "programmeStructureId",
                       se.admission_session_id AS "admissionSessionId", acs.session_code AS "admissionSessionCode",
                       se.current_semester_id AS "currentSemesterId", sem.semester_name AS "currentSemesterName",
                       ph.phase_name AS "currentPhaseName",
                       se.current_academic_year AS "currentAcademicYear",
                       se.backlog_count AS "backlogCount", se.enrolment_status AS "enrolmentStatus",
                       se.admission_date AS "admissionDate", se.expected_completion_date AS "expectedCompletionDate",
                       se.created_at AS "createdAt", se.updated_at AS "updatedAt", se.version
                """,
                """
                FROM student_enrolments se
                JOIN universities u ON u.id = se.university_id
                JOIN programme_offerings po ON po.id = se.programme_offering_id
                JOIN academic_departments d ON d.id = po.department_id
                JOIN programmes pr ON pr.id = po.programme_id
                LEFT JOIN specialisations sp ON sp.id = po.specialisation_id
                JOIN academic_sessions acs ON acs.id = se.admission_session_id
                JOIN semesters sem ON sem.id = se.current_semester_id
                LEFT JOIN programme_phases ph ON ph.id = sem.phase_id
                """,
                "se.id"
        ));

        // 21. Assessment Schemes
        map.put(RES_ASSESSMENT_SCHEMES, def(
                RES_ASSESSMENT_SCHEMES, "Assessment Schemes", "createdAt", SortDirection.DESC,
                List.of(
                        ref("universityId", "University", new DropdownSource("/api/v1/academic/universities", "id", "name", null, null)),
                        ref("programmeStructureId", "Structure", null),
                        txt("subjectName", "Subject Name", true),
                        txt("effectiveSubjectCode", "Subject Code", true),
                        num("schemeVersion", "Version"),
                        num("maximumMarks", "Max Marks"),
                        num("passingMarks", "Passing Marks"),
                        enm("status", "Status", List.of("DRAFT", "APPROVED", "RETIRED")),
                        ref("approvedBy", "Approved By", null),
                        dt("approvedAt", "Approved Date"),
                        date("effectiveFrom", "Effective From"),
                        dt("createdAt", "Created Date")
                ),
                colMap(
                        col("universityId", "po.university_id", SqlValueType.UUID),
                        col("programmeStructureId", "a.programme_structure_id", SqlValueType.UUID),
                        col("subjectName", "sub.subject_name", SqlValueType.TEXT),
                        col("effectiveSubjectCode", "COALESCE(m.subject_code_override, sub.subject_code)", SqlValueType.TEXT),
                        col("schemeVersion", "a.scheme_version", SqlValueType.INTEGER),
                        col("maximumMarks", "a.maximum_marks", SqlValueType.DECIMAL),
                        col("passingMarks", "a.passing_marks", SqlValueType.DECIMAL),
                        col("status", "a.status", SqlValueType.TEXT),
                        col("approvedBy", "a.approved_by", SqlValueType.UUID),
                        col("approvedAt", "a.approved_at", SqlValueType.TIMESTAMPTZ),
                        col("effectiveFrom", "a.effective_from", SqlValueType.LOCAL_DATE),
                        col("createdAt", "a.created_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT a.id, po.university_id AS "universityId", a.programme_structure_id AS "programmeStructureId",
                       a.programme_subject_mapping_id AS "programmeSubjectMappingId",
                       sub.subject_name AS "subjectName",
                       COALESCE(m.subject_code_override, sub.subject_code) AS "effectiveSubjectCode",
                       a.scheme_version AS "schemeVersion", a.maximum_marks AS "maximumMarks",
                       a.passing_marks AS "passingMarks", a.theory_marks AS "theoryMarks",
                       a.practical_marks AS "practicalMarks", a.internal_marks AS "internalMarks",
                       a.external_marks AS "externalMarks", a.status, a.approved_by AS "approvedBy",
                       a.approved_at AS "approvedAt", a.effective_from AS "effectiveFrom", a.effective_to AS "effectiveTo",
                       a.created_at AS "createdAt", a.updated_at AS "updatedAt", a.version
                """,
                """
                FROM assessment_schemes a
                JOIN programme_structures ps ON ps.id = a.programme_structure_id
                JOIN programme_offerings po ON po.id = ps.programme_offering_id
                JOIN programme_subject_mappings m ON m.id = a.programme_subject_mapping_id
                JOIN subjects sub ON sub.id = m.subject_id
                """,
                "a.id"
        ));

        // 22. Question Bank Versions
        map.put(RES_QUESTION_BANK, def(
                RES_QUESTION_BANK, "Question Bank", "createdAt", SortDirection.DESC,
                List.of(
                        txt("questionCode", "Question ID / Code", true),
                        txt("questionText", "Question Text", true),
                        txt("subjectName", "Subject", true),
                        ref("subjectId", "Subject ID", null),
                        enm("questionType", "Question Type", questionTypes),
                        enm("difficulty", "Difficulty Level", difficulties),
                        num("maximumMarks", "Marks"),
                        num("answerWordLimit", "Word Limit"),
                        enm("status", "Publication Status", List.of("DRAFT", "PUBLISHED")),
                        ref("createdBy", "Created By", null),
                        ref("publishedBy", "Published By", null),
                        dt("createdAt", "Created Date"),
                        dt("publishedAt", "Published Date")
                ),
                colMap(
                        col("questionCode", "v.question_code", SqlValueType.TEXT),
                        col("questionText", "v.question_text", SqlValueType.TEXT),
                        col("subjectName", "qs.name", SqlValueType.TEXT),
                        col("subjectId", "v.subject_id", SqlValueType.UUID),
                        col("questionType", "v.question_type", SqlValueType.TEXT),
                        col("difficulty", "v.difficulty", SqlValueType.TEXT),
                        col("maximumMarks", "v.maximum_marks", SqlValueType.DECIMAL),
                        col("answerWordLimit", "v.answer_word_limit", SqlValueType.INTEGER),
                        col("status", "v.status", SqlValueType.TEXT),
                        col("createdBy", "v.created_by", SqlValueType.UUID),
                        col("publishedBy", "v.published_by", SqlValueType.UUID),
                        col("createdAt", "v.created_at", SqlValueType.TIMESTAMPTZ),
                        col("publishedAt", "v.published_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT v.id, v.question_id AS "questionId", v.version_number AS "versionNumber",
                       v.question_code AS "questionCode", v.question_text AS "text", v.question_text AS "questionText",
                       v.subject_id AS "subjectId", qs.name AS "subjectName",
                       v.question_type AS "questionType", v.difficulty,
                       v.maximum_marks AS "maximumMarks", v.answer_word_limit AS "answerWordLimit",
                       v.status, v.created_by AS "createdBy", v.published_by AS "publishedBy",
                       v.created_at AS "createdAt", v.published_at AS "publishedAt"
                """,
                """
                FROM question_bank_versions v
                JOIN question_bank_questions q ON q.id = v.question_id
                LEFT JOIN question_bank_subjects qs ON qs.id = v.subject_id
                """,
                "v.id"
        ));

        // 23. Question Paper Blueprints
        map.put(RES_BLUEPRINTS, def(
                RES_BLUEPRINTS, "Question Paper Blueprints", "createdAt", SortDirection.DESC,
                List.of(
                        txt("blueprintCode", "Blueprint Code", true),
                        txt("title", "Blueprint Title", true),
                        ref("universityId", "University", new DropdownSource("/api/v1/academic/universities", "id", "name", null, null)),
                        txt("universityName", "University Name", true),
                        ref("examId", "Examination", null),
                        ref("subjectId", "Subject", new DropdownSource("/api/v1/academic/subjects", "id", "subjectName", "universityId", "universityId")),
                        txt("subjectName", "Subject Name", true),
                        ref("semesterId", "Semester", null),
                        txt("semesterName", "Semester", true),
                        num("blueprintVersion", "Version"),
                        num("maximumMarks", "Max Marks"),
                        num("durationMinutes", "Duration (min)"),
                        enm("status", "Approval Status", List.of("DRAFT", "APPROVED", "ARCHIVED")),
                        ref("createdBy", "Created By", null),
                        ref("approvedBy", "Approved By", null),
                        dt("approvedAt", "Approved Date"),
                        dt("createdAt", "Created Date"),
                        dt("updatedAt", "Updated Date")
                ),
                colMap(
                        col("blueprintCode", "b.blueprint_code", SqlValueType.TEXT),
                        col("title", "b.title", SqlValueType.TEXT),
                        col("universityId", "b.university_id", SqlValueType.UUID),
                        col("universityName", "u.name", SqlValueType.TEXT),
                        col("examId", "b.exam_id", SqlValueType.UUID),
                        col("subjectId", "b.subject_id", SqlValueType.UUID),
                        col("subjectName", "s.subject_name", SqlValueType.TEXT),
                        col("semesterId", "b.semester_id", SqlValueType.UUID),
                        col("semesterName", "sem.semester_name", SqlValueType.TEXT),
                        col("blueprintVersion", "b.blueprint_version", SqlValueType.INTEGER),
                        col("maximumMarks", "b.maximum_marks", SqlValueType.DECIMAL),
                        col("durationMinutes", "b.duration_minutes", SqlValueType.INTEGER),
                        col("status", "b.status", SqlValueType.TEXT),
                        col("createdBy", "b.created_by", SqlValueType.UUID),
                        col("approvedBy", "b.approved_by", SqlValueType.UUID),
                        col("approvedAt", "b.approved_at", SqlValueType.TIMESTAMPTZ),
                        col("createdAt", "b.created_at", SqlValueType.TIMESTAMPTZ),
                        col("updatedAt", "b.updated_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT b.id, b.blueprint_code AS "blueprintCode", b.title,
                       b.university_id AS "universityId", u.name AS "universityName",
                       b.exam_id AS "examId", b.subject_id AS "subjectId", s.subject_name AS "subjectName",
                       b.semester_id AS "semesterId", sem.semester_name AS "semesterName",
                       b.blueprint_version AS "blueprintVersion", b.maximum_marks AS "maximumMarks",
                       b.duration_minutes AS "durationMinutes", b.status,
                       COALESCE((SELECT COUNT(*) FROM question_paper_blueprint_sections bs WHERE bs.blueprint_id = b.id), 0) AS "sectionCount",
                       COALESCE((SELECT SUM(bs.section_total_marks) FROM question_paper_blueprint_sections bs WHERE bs.blueprint_id = b.id), 0) AS "totalAttemptableMarks",
                       b.created_by AS "createdBy", b.approved_by AS "approvedBy", b.approved_at AS "approvedAt",
                       b.created_at AS "createdAt", b.updated_at AS "updatedAt"
                """,
                """
                FROM question_paper_blueprints b
                LEFT JOIN universities u ON u.id = b.university_id
                LEFT JOIN subjects s ON s.id = b.subject_id
                LEFT JOIN semesters sem ON sem.id = b.semester_id
                """,
                "b.id"
        ));

        // 24. Approval Workflows
        map.put(RES_APPROVALS, def(
                RES_APPROVALS, "Approval Workflows", "submittedAt", SortDirection.DESC,
                List.of(
                        enm("entityType", "Request Type", List.of("QUESTION", "QUESTION_PAPER", "EXAMINATION", "ASSESSMENT_SCHEME", "ENROLMENT")),
                        ref("entityId", "Request ID", null),
                        enm("currentStage", "Current Stage", List.of("FACULTY_DRAFT", "DEPARTMENT_REVIEW", "EXAM_CONTROLLER_REVIEW", "UNIVERSITY_ADMIN_APPROVAL", "PUBLISHED", "RETURNED")),
                        enm("status", "Approval Status", List.of("PENDING", "IN_REVIEW", "APPROVED", "REJECTED", "RETURNED")),
                        ref("submittedBy", "Submitted By", null),
                        ref("decidedBy", "Current/Last Approver", null),
                        dt("submittedAt", "Submitted Date"),
                        dt("decidedAt", "Decision Date"),
                        dt("createdAt", "Created Date"),
                        dt("updatedAt", "Updated Date")
                ),
                Map.of(
                        "entityType", col("entityType", "w.entity_type", SqlValueType.TEXT),
                        "entityId", col("entityId", "w.entity_id", SqlValueType.UUID),
                        "currentStage", col("currentStage", "w.current_stage", SqlValueType.TEXT),
                        "status", col("status", "w.status", SqlValueType.TEXT),
                        "submittedBy", col("submittedBy", "w.submitted_by", SqlValueType.UUID),
                        "decidedBy", col("decidedBy", "w.decided_by", SqlValueType.UUID),
                        "submittedAt", col("submittedAt", "w.submitted_at", SqlValueType.TIMESTAMPTZ),
                        "decidedAt", col("decidedAt", "w.decided_at", SqlValueType.TIMESTAMPTZ),
                        "createdAt", col("createdAt", "w.created_at", SqlValueType.TIMESTAMPTZ),
                        "updatedAt", col("updatedAt", "w.updated_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT w.id, w.entity_type AS "entityType", w.entity_id AS "entityId",
                       w.current_stage AS "currentStage", w.status,
                       w.submitted_by AS "submittedBy", w.submitted_at AS "submittedAt",
                       w.decided_by AS "decidedBy", w.decided_at AS "decidedAt",
                       w.created_at AS "createdAt", w.updated_at AS "updatedAt", w.version
                """,
                "FROM approval_workflows w",
                "w.id"
        ));

        // 25. Proctoring Incidents
        map.put(RES_PROCTOR_INCIDENTS, def(
                RES_PROCTOR_INCIDENTS, "Proctoring Incidents", "createdAt", SortDirection.DESC,
                List.of(
                        ref("examId", "Examination", null),
                        txt("examName", "Examination Name", true),
                        ref("examAttemptId", "Attempt ID", null),
                        ref("candidateId", "Student", null),
                        enm("incidentType", "Incident Type", List.of("CANDIDATE_TECHNICAL_ISSUE", "MONITORING_ALERT", "ACTIVITY_DETECTION_ALERT", "MANUAL_REPORT")),
                        enm("reviewStatus", "Incident Status", List.of("OPEN", "UNDER_REVIEW", "NEEDS_MORE_INFORMATION", "DISMISSED", "CONFIRMED_POLICY_VIOLATION", "RESOLVED")),
                        txt("description", "Description", true),
                        ref("reportedBy", "Reported By", null),
                        dt("createdAt", "Incident Date"),
                        dt("updatedAt", "Updated Date")
                ),
                Map.of(
                        "examId", col("examId", "ea.exam_id", SqlValueType.UUID),
                        "examName", col("examName", "e.exam_name", SqlValueType.TEXT),
                        "examAttemptId", col("examAttemptId", "mi.exam_attempt_id", SqlValueType.UUID),
                        "candidateId", col("candidateId", "ea.candidate_id", SqlValueType.UUID),
                        "incidentType", col("incidentType", "mi.incident_type", SqlValueType.TEXT),
                        "reviewStatus", col("reviewStatus", "mi.review_status", SqlValueType.TEXT),
                        "description", col("description", "mi.description", SqlValueType.TEXT),
                        "reportedBy", col("reportedBy", "mi.reported_by", SqlValueType.UUID),
                        "createdAt", col("createdAt", "mi.created_at", SqlValueType.TIMESTAMPTZ),
                        "updatedAt", col("updatedAt", "mi.updated_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT mi.id, ea.exam_id AS "examId", e.exam_name AS "examName",
                       mi.exam_attempt_id AS "examAttemptId", ea.candidate_id AS "candidateId",
                       mi.incident_type AS "incidentType", mi.review_status AS "status", mi.review_status AS "reviewStatus",
                       mi.description, mi.reported_by AS "reportedBy",
                       mi.created_at AS "createdAt", mi.updated_at AS "updatedAt"
                """,
                "FROM monitoring_incidents mi JOIN exam_attempts ea ON ea.id = mi.exam_attempt_id JOIN examinations e ON e.id = ea.exam_id",
                "mi.id"
        ));

        // 26. Proctoring Monitoring Sessions
        String connStatusExpr = "CASE WHEN EXTRACT(EPOCH FROM (CURRENT_TIMESTAMP - ms.last_heartbeat_at)) <= 90 THEN 'ONLINE' ELSE 'INTERRUPTED' END";
        map.put(RES_PROCTOR_SESSIONS, def(
                RES_PROCTOR_SESSIONS, "Monitoring Sessions", "lastHeartbeatAt", SortDirection.DESC,
                List.of(
                        ref("examId", "Examination", null),
                        txt("examName", "Examination Name", true),
                        ref("attemptId", "Attempt ID", null),
                        ref("candidateId", "Student", null),
                        enm("connectionStatus", "Connection Status", List.of("ONLINE", "INTERRUPTED")),
                        enm("attemptStatus", "Attempt Status", attemptStatuses),
                        dt("createdAt", "Started Date"),
                        dt("lastHeartbeatAt", "Last Heartbeat")
                ),
                Map.of(
                        "examId", col("examId", "ea.exam_id", SqlValueType.UUID),
                        "examName", col("examName", "e.exam_name", SqlValueType.TEXT),
                        "attemptId", col("attemptId", "ms.attempt_id", SqlValueType.UUID),
                        "candidateId", col("candidateId", "ea.candidate_id", SqlValueType.UUID),
                        "connectionStatus", col("connectionStatus", connStatusExpr, SqlValueType.TEXT),
                        "attemptStatus", col("attemptStatus", "ea.status", SqlValueType.TEXT),
                        "createdAt", col("createdAt", "ms.created_at", SqlValueType.TIMESTAMPTZ),
                        "lastHeartbeatAt", col("lastHeartbeatAt", "ms.last_heartbeat_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT ms.id, ea.exam_id AS "examId", e.exam_name AS "examName",
                       ms.attempt_id AS "attemptId", ea.candidate_id AS "candidateId",
                       %s AS "connectionStatus", ea.status AS "attemptStatus",
                       ms.created_at AS "createdAt", ms.last_heartbeat_at AS "lastHeartbeatAt"
                """.formatted(connStatusExpr),
                "FROM monitoring_sessions ms JOIN exam_attempts ea ON ea.id = ms.attempt_id JOIN examinations e ON e.id = ea.exam_id",
                "ms.id"
        ));

        // 27. Proctoring Admit Cards
        map.put(RES_PROCTOR_ADMIT_CARDS, def(
                RES_PROCTOR_ADMIT_CARDS, "Admit Card Verifications", "createdAt", SortDirection.DESC,
                List.of(
                        ref("examId", "Examination", null),
                        txt("examName", "Examination Name", true),
                        ref("candidateId", "Student", null),
                        txt("declaredName", "Declared Name", true),
                        txt("declaredEnrolmentNumber", "Enrollment Number", true),
                        enm("status", "Status", List.of("PENDING_REVIEW", "APPROVED", "REJECTED")),
                        dt("reviewedAt", "Reviewed Date"),
                        dt("createdAt", "Uploaded Date")
                ),
                Map.of(
                        "examId", col("examId", "ac.exam_id", SqlValueType.UUID),
                        "examName", col("examName", "e.exam_name", SqlValueType.TEXT),
                        "candidateId", col("candidateId", "ac.candidate_id", SqlValueType.UUID),
                        "declaredName", col("declaredName", "ac.declared_name", SqlValueType.TEXT),
                        "declaredEnrolmentNumber", col("declaredEnrolmentNumber", "ac.declared_enrolment_number", SqlValueType.TEXT),
                        "status", col("status", "ac.status", SqlValueType.TEXT),
                        "reviewedAt", col("reviewedAt", "ac.reviewed_at", SqlValueType.TIMESTAMPTZ),
                        "createdAt", col("createdAt", "ac.created_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT ac.id, ac.exam_id AS "examId", e.exam_name AS "examName",
                       ac.candidate_id AS "candidateId", ac.declared_name AS "declaredName",
                       ac.declared_enrolment_number AS "declaredEnrolmentNumber",
                       ac.status, ac.extraction_status AS "extractionStatus",
                       ac.reviewed_by AS "reviewedBy", ac.reviewed_at AS "reviewedAt",
                       ac.created_at AS "createdAt", ac.updated_at AS "updatedAt"
                """,
                "FROM exam_admit_cards ac JOIN examinations e ON e.id = ac.exam_id",
                "ac.id"
        ));

        // 28. Proctoring Room Inspections
        map.put(RES_PROCTOR_ROOM_INSPECTIONS, def(
                RES_PROCTOR_ROOM_INSPECTIONS, "Room Inspections", "updatedAt", SortDirection.DESC,
                List.of(
                        ref("examId", "Examination", null),
                        txt("examName", "Examination Name", true),
                        ref("candidateId", "Student", null),
                        enm("status", "Status", List.of("NOT_STARTED", "IN_PROGRESS", "PENDING_REVIEW", "APPROVED", "REJECTED", "REINSPECTION_REQUIRED")),
                        dt("reviewedAt", "Reviewed Date"),
                        dt("createdAt", "Created Date"),
                        dt("updatedAt", "Updated Date")
                ),
                Map.of(
                        "examId", col("examId", "ri.exam_id", SqlValueType.UUID),
                        "examName", col("examName", "e.exam_name", SqlValueType.TEXT),
                        "candidateId", col("candidateId", "ri.candidate_id", SqlValueType.UUID),
                        "status", col("status", "ri.status", SqlValueType.TEXT),
                        "reviewedAt", col("reviewedAt", "ri.reviewed_at", SqlValueType.TIMESTAMPTZ),
                        "createdAt", col("createdAt", "ri.created_at", SqlValueType.TIMESTAMPTZ),
                        "updatedAt", col("updatedAt", "ri.updated_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT ri.id, ri.exam_id AS "examId", e.exam_name AS "examName",
                       ri.candidate_id AS "candidateId", ri.status, ri.candidate_notes AS "candidateNotes",
                       ri.reviewed_by AS "reviewedBy", ri.reviewed_at AS "reviewedAt",
                       ri.created_at AS "createdAt", ri.updated_at AS "updatedAt"
                """,
                "FROM room_inspections ri JOIN examinations e ON e.id = ri.exam_id",
                "ri.id"
        ));

        // 29. Proctoring Recordings
        map.put(RES_PROCTOR_RECORDINGS, def(
                RES_PROCTOR_RECORDINGS, "Exam Recordings", "startedAt", SortDirection.DESC,
                List.of(
                        ref("examId", "Examination", null),
                        txt("examName", "Examination Name", true),
                        ref("candidateId", "Student", null),
                        enm("recordingType", "Recording Type", List.of("WEBCAM", "WEBCAM_AUDIO", "SCREEN_SHARE")),
                        enm("status", "Status", List.of("INITIALIZED", "RECORDING", "UPLOADING", "FINALIZED", "INCOMPLETE", "FAILED")),
                        num("receivedChunks", "Received Chunks"),
                        dt("startedAt", "Recording Date"),
                        dt("finalizedAt", "Finalized Date")
                ),
                Map.of(
                        "examId", col("examId", "mr.exam_id", SqlValueType.UUID),
                        "examName", col("examName", "e.exam_name", SqlValueType.TEXT),
                        "candidateId", col("candidateId", "mr.candidate_id", SqlValueType.UUID),
                        "recordingType", col("recordingType", "mr.recording_type", SqlValueType.TEXT),
                        "status", col("status", "mr.status", SqlValueType.TEXT),
                        "receivedChunks", col("receivedChunks", "mr.received_chunks", SqlValueType.INTEGER),
                        "startedAt", col("startedAt", "mr.started_at", SqlValueType.TIMESTAMPTZ),
                        "finalizedAt", col("finalizedAt", "mr.finalized_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT mr.id, mr.exam_id AS "examId", e.exam_name AS "examName",
                       mr.exam_attempt_id AS "examAttemptId", mr.candidate_id AS "candidateId",
                       mr.recording_type AS "recordingType", mr.status,
                       mr.expected_chunks AS "expectedChunks", mr.received_chunks AS "receivedChunks",
                       mr.total_size_bytes AS "totalSizeBytes",
                       mr.started_at AS "startedAt", mr.ended_at AS "endedAt", mr.finalized_at AS "finalizedAt"
                """,
                "FROM monitoring_recordings mr JOIN examinations e ON e.id = mr.exam_id",
                "mr.id"
        ));

        // 30. Proctoring Screenshots
        map.put(RES_PROCTOR_SCREENSHOTS, def(
                RES_PROCTOR_SCREENSHOTS, "Screenshot Evidence", "capturedAt", SortDirection.DESC,
                List.of(
                        ref("examId", "Examination", null),
                        txt("examName", "Examination Name", true),
                        ref("candidateId", "Student", null),
                        enm("source", "Evidence Source", List.of("WEBCAM", "SCREEN_SHARE", "SUPERVISOR_UPLOAD")),
                        txt("eventDescription", "Event Description", true),
                        dt("capturedAt", "Captured Date")
                ),
                Map.of(
                        "examId", col("examId", "ms.exam_id", SqlValueType.UUID),
                        "examName", col("examName", "e.exam_name", SqlValueType.TEXT),
                        "candidateId", col("candidateId", "ms.candidate_id", SqlValueType.UUID),
                        "source", col("source", "ms.source", SqlValueType.TEXT),
                        "eventDescription", col("eventDescription", "ms.event_description", SqlValueType.TEXT),
                        "capturedAt", col("capturedAt", "ms.captured_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT ms.id, ms.exam_id AS "examId", e.exam_name AS "examName",
                       ms.exam_attempt_id AS "examAttemptId", ms.candidate_id AS "candidateId",
                       ms.source, ms.candidate_description AS "candidateDescription",
                       ms.event_description AS "eventDescription",
                       ms.captured_at AS "capturedAt", ms.created_at AS "createdAt"
                """,
                "FROM monitoring_screenshots ms JOIN examinations e ON e.id = ms.exam_id",
                "ms.id"
        ));

        // 31. Proctoring Activity Detections
        map.put(RES_PROCTOR_DETECTIONS, def(
                RES_PROCTOR_DETECTIONS, "Activity Detection Events", "detectedAt", SortDirection.DESC,
                List.of(
                        ref("examId", "Examination", null),
                        txt("examName", "Examination Name", true),
                        ref("candidateId", "Student", null),
                        enm("eventType", "Event Type", List.of("MULTIPLE_PERSONS_VISIBLE", "CANDIDATE_OUT_OF_FRAME", "CAMERA_OBSTRUCTED", "CAMERA_DISCONNECTED", "POSSIBLE_PHONE_VISIBLE", "TAB_HIDDEN", "FULLSCREEN_EXITED", "MONITORING_INTERRUPTED")),
                        txt("providerName", "Provider", true),
                        num("confidence", "Confidence"),
                        bool("forwardedToIncident", "Forwarded To Incident"),
                        dt("detectedAt", "Detected Date")
                ),
                Map.of(
                        "examId", col("examId", "ea.exam_id", SqlValueType.UUID),
                        "examName", col("examName", "e.exam_name", SqlValueType.TEXT),
                        "candidateId", col("candidateId", "ea.candidate_id", SqlValueType.UUID),
                        "eventType", col("eventType", "adr.event_type", SqlValueType.TEXT),
                        "providerName", col("providerName", "adr.provider_name", SqlValueType.TEXT),
                        "confidence", col("confidence", "adr.confidence", SqlValueType.DECIMAL),
                        "forwardedToIncident", col("forwardedToIncident", "adr.forwarded_to_incident", SqlValueType.BOOLEAN),
                        "detectedAt", col("detectedAt", "adr.detected_at", SqlValueType.TIMESTAMPTZ)
                ),
                """
                SELECT adr.id, ea.exam_id AS "examId", e.exam_name AS "examName",
                       adr.attempt_id AS "attemptId", ea.candidate_id AS "candidateId",
                       adr.event_type AS "eventType", adr.provider_name AS "providerName",
                       adr.confidence, adr.threshold_applied AS "thresholdApplied",
                       adr.forwarded_to_incident AS "forwardedToIncident",
                       adr.incident_id AS "incidentId", adr.detected_at AS "detectedAt"
                """,
                "FROM activity_detection_results adr JOIN exam_attempts ea ON ea.id = adr.attempt_id JOIN examinations e ON e.id = ea.exam_id",
                "adr.id"
        ));

        // 32 & 33. Legacy Enrollments (Student & Admin)
        List<FieldMetadata> legacyEnrolFields = List.of(
                txt("enrollmentNumber", "Enrollment Number", true),
                txt("academicYear", "Academic Year", true),
                num("semester", "Semester"),
                enm("status", "Status", List.of("DRAFT", "SUBMITTED", "UNDER_REVIEW", "APPROVED", "REJECTED", "SUSPENDED", "REVOKED")),
                dt("submittedAt", "Submitted Date"),
                dt("approvedAt", "Approved Date"),
                dt("createdAt", "Created Date")
        );
        Map<String, ColumnMapping> legacyEnrolCols = Map.of(
                "enrollmentNumber", col("enrollmentNumber", "se.enrollment_number", SqlValueType.TEXT),
                "academicYear", col("academicYear", "se.academic_year", SqlValueType.TEXT),
                "semester", col("semester", "se.semester", SqlValueType.INTEGER),
                "status", col("status", "se.status", SqlValueType.TEXT),
                "submittedAt", col("submittedAt", "se.submitted_at", SqlValueType.TIMESTAMPTZ),
                "approvedAt", col("approvedAt", "se.approved_at", SqlValueType.TIMESTAMPTZ),
                "createdAt", col("createdAt", "se.created_at", SqlValueType.TIMESTAMPTZ)
        );
        String legacySelect = """
                SELECT se.id, se.student_id AS "studentId", se.enrollment_number AS "enrollmentNumber",
                       se.institution_id AS "institutionId", se.course_id AS "courseId",
                       se.academic_year AS "academicYear", se.semester, se.status,
                       se.rejection_reason AS "rejectionReason",
                       se.submitted_at AS "submittedAt", se.approved_at AS "approvedAt",
                       se.created_at AS "createdAt", se.updated_at AS "updatedAt"
                """;
        map.put(RES_LEGACY_ENROLLMENTS_ME, def(RES_LEGACY_ENROLLMENTS_ME, "My Enrolment Applications", "createdAt", SortDirection.DESC, legacyEnrolFields, legacyEnrolCols, legacySelect, "FROM student_enrollments se", "se.id"));
        map.put(RES_LEGACY_ENROLLMENTS_PENDING, def(RES_LEGACY_ENROLLMENTS_PENDING, "Pending Enrolment Applications", "submittedAt", SortDirection.ASC, legacyEnrolFields, legacyEnrolCols, legacySelect, "FROM student_enrollments se", "se.id"));

        this.definitions = Map.copyOf(map);
    }

    public ResourceDefinition getRequired(String resourceKey) {
        ResourceDefinition d = definitions.get(resourceKey);
        if (d == null) {
            throw new IllegalArgumentException("Unknown query resource: " + resourceKey);
        }
        return d;
    }

    public Optional<ResourceDefinition> find(String resourceKey) {
        return Optional.ofNullable(definitions.get(resourceKey));
    }

    private static ResourceDefinition def(
            String key, String title, String defaultSort, SortDirection dir,
            List<FieldMetadata> fields, Map<String, ColumnMapping> cols,
            String selectSql, String fromSql, String pk
    ) {
        return new ResourceDefinition(
                new ResourceQuerySchema(key, title, defaultSort, dir, false, ALL_FORMATS, fields),
                cols, selectSql, fromSql, pk
        );
    }

    private static Map<String, ColumnMapping> colMap(ColumnMapping... items) {
        Map<String, ColumnMapping> m = new LinkedHashMap<>();
        for (ColumnMapping c : items) m.put(c.field(), c);
        return Map.copyOf(m);
    }

    private static ColumnMapping col(String f, String expr, SqlValueType type) { return new ColumnMapping(f, expr, type); }
    private static FieldMetadata txt(String f, String l, boolean searchable) { return FieldMetadata.builder(f, l, FilterDataType.TEXT).searchable(searchable).build(); }
    private static FieldMetadata num(String f, String l) { return FieldMetadata.builder(f, l, FilterDataType.NUMBER).build(); }
    private static FieldMetadata bool(String f, String l) { return FieldMetadata.builder(f, l, FilterDataType.BOOLEAN).build(); }
    private static FieldMetadata date(String f, String l) { return FieldMetadata.builder(f, l, FilterDataType.DATE).dateRangeSupported(true).build(); }
    private static FieldMetadata dt(String f, String l) { return FieldMetadata.builder(f, l, FilterDataType.DATE_TIME).dateRangeSupported(true).build(); }
    private static FieldMetadata enm(String f, String l, List<String> vals) { return FieldMetadata.builder(f, l, FilterDataType.ENUM).enumValues(vals).build(); }
    private static FieldMetadata ref(String f, String l, DropdownSource ds) { return FieldMetadata.builder(f, l, FilterDataType.REFERENCE).dropdownSource(ds).build(); }
}
