package com.lms.exam.service.academic;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Centralised readiness evaluator reused by dashboards, next-action guidance,
 * and examination publication checks. Queries authoritative PostgreSQL state
 * directly so business records are never duplicated.
 */
@Service
public class WorkflowReadinessService {
    private final JdbcTemplate jdbc;

    public WorkflowReadinessService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public record ReadinessResult(
            String workflowType,
            UUID resourceId,
            String currentStage,
            boolean ready,
            List<String> completedPrerequisites,
            List<String> missingPrerequisites,
            List<String> blockingErrors,
            String recommendedNextAction) {
    }

    public ReadinessResult evaluateUniversityReadiness(UUID orgId, UUID universityId) {
        List<String> done = new ArrayList<>();
        List<String> missing = new ArrayList<>();

        long depts = count("SELECT COUNT(*) FROM academic_departments WHERE organisation_id = ? AND status = 'ACTIVE' AND (CAST(? AS UUID) IS NULL OR university_id = CAST(? AS UUID))", orgId, universityId, universityId);
        long sessions = count("SELECT COUNT(*) FROM academic_sessions WHERE organisation_id = ? AND status = 'ACTIVE' AND (CAST(? AS UUID) IS NULL OR university_id = CAST(? AS UUID))", orgId, universityId, universityId);
        long subjects = count("SELECT COUNT(*) FROM subjects WHERE organisation_id = ? AND status = 'ACTIVE' AND (CAST(? AS UUID) IS NULL OR university_id = CAST(? AS UUID))", orgId, universityId, universityId);
        long structures = count("SELECT COUNT(*) FROM programme_structures WHERE organisation_id = ? AND status = 'ACTIVE'", orgId);
        long blueprints = count("SELECT COUNT(*) FROM question_paper_blueprints WHERE organisation_id = ? AND status = 'APPROVED' AND (CAST(? AS UUID) IS NULL OR university_id = CAST(? AS UUID))", orgId, universityId, universityId);

        if (depts > 0) done.add("Active departments configured (" + depts + ")");
        else missing.add("Configure at least one active department");

        if (sessions > 0) done.add("Academic sessions configured (" + sessions + ")");
        else missing.add("Create an active academic session");

        if (structures > 0) done.add("Programme structures configured (" + structures + ")");
        else missing.add("Configure programme structure and semesters");

        if (subjects > 0) done.add("Active subjects configured (" + subjects + ")");
        else missing.add("Add subjects and map them to semesters");

        if (blueprints > 0) done.add("Approved question paper blueprints (" + blueprints + ")");
        else missing.add("Approve at least one question paper blueprint");

        boolean ready = missing.isEmpty();
        String next = ready
                ? "Create and schedule examinations"
                : missing.getFirst();

        return new ReadinessResult(
                "UNIVERSITY_CONFIGURATION",
                universityId,
                ready ? "READY" : "INCOMPLETE",
                ready,
                done,
                missing,
                ready ? List.of() : List.of("Complete missing academic configuration before publishing examinations."),
                next);
    }

    public ReadinessResult evaluateExaminationReadiness(UUID orgId, UUID examId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT status, passing_marks, duration_minutes
                FROM examinations
                WHERE organisation_id = ? AND id = ?
                """, orgId, examId);
        if (rows.isEmpty()) {
            return new ReadinessResult(
                    "EXAMINATION_PUBLICATION", examId, "NOT_FOUND", false,
                    List.of(), List.of("Examination does not exist"),
                    List.of("Examination not found in your organisation."),
                    "Return to Examinations list");
        }

        String status = String.valueOf(rows.getFirst().get("status"));
        List<String> done = new ArrayList<>();
        List<String> missing = new ArrayList<>();

        long sections = count("SELECT COUNT(*) FROM exam_sections WHERE exam_id = ?", examId);
        long schedules = count("SELECT COUNT(*) FROM exam_schedules WHERE exam_id = ? AND status = 'SCHEDULED' AND end_time > CURRENT_TIMESTAMP", examId);
        long papers = count("SELECT COUNT(*) FROM exam_paper_snapshots WHERE exam_id = ? AND status IN ('DRAFT', 'PUBLISHED')", examId);

        if (sections > 0) done.add("Sections configured (" + sections + ")");
        else missing.add("Add at least one exam section");

        if (papers > 0) done.add("Question paper snapshot available");
        else missing.add("Create and validate a question paper");

        if (schedules > 0) done.add("Upcoming/active examination schedule configured");
        else missing.add("Configure an upcoming examination schedule");

        if ("APPROVED".equals(status) || "PUBLISHED".equals(status)) done.add("Examination approved");
        else missing.add("Submit for independent approval (current status: " + status + ")");

        boolean ready = missing.isEmpty();
        return new ReadinessResult(
                "EXAMINATION_PUBLICATION",
                examId,
                status,
                ready,
                done,
                missing,
                ready ? List.of() : List.of("Examination cannot be published until all prerequisites pass."),
                ready ? ("PUBLISHED".equals(status) ? "Monitor live examination" : "Publish Examination") : missing.getFirst());
    }

    private long count(String sql, Object... args) {
        try {
            Long value = jdbc.queryForObject(sql, Long.class, args);
            return value == null ? 0L : value;
        } catch (Exception ignored) {
            return 0L;
        }
    }
}
