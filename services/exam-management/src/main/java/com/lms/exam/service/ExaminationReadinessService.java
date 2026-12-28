package com.lms.exam.service;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Three-level authoritative readiness evaluator:
 * 1. APPROVAL_READINESS   - checks prerequisites required before approving an exam
 * 2. PUBLICATION_READINESS - mirrors PaperServiceImpl.publish(...) exactly
 * 3. EXAM_START_READINESS  - checks published exam, active window, and optional student eligibility
 */
@Service
public class ExaminationReadinessService {
    private final JdbcTemplate jdbc;

    public ExaminationReadinessService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public enum ReadinessType {
        APPROVAL_READINESS,
        PUBLICATION_READINESS,
        EXAM_START_READINESS
    }

    public enum CheckStatus {
        PASSED,
        FAILED,
        WARNING,
        NOT_APPLICABLE
    }

    public record ReadinessCheck(
            String code,
            String name,
            CheckStatus status,
            String message,
            String requiredAction) {}

    public record ExamReadinessResult(
            UUID examId,
            ReadinessType readinessType,
            boolean ready,
            List<ReadinessCheck> checks) {}

    public ExamReadinessResult validateApprovalReadiness(UUID orgId, UUID examId) {
        List<ReadinessCheck> checks = new ArrayList<>();
        Map<String, Object> exam = loadExam(orgId, examId);
        if (exam == null) {
            checks.add(fail("EXAM_EXISTS", "Examination Exists", "Examination was not found in your organisation.", "RETURN_TO_LIST"));
            return new ExamReadinessResult(examId, ReadinessType.APPROVAL_READINESS, false, checks);
        }

        String status = String.valueOf(exam.get("status"));
        checks.add(pass("EXAM_EXISTS", "Examination Exists", "Examination record found (" + status + ")."));

        long settingsCount = count("SELECT COUNT(*) FROM exam_settings WHERE exam_id = ?", examId);
        checks.add(settingsCount > 0
                ? pass("EXAM_SETTINGS", "Examination Settings", "Attempt, proctoring, and candidate settings configured.")
                : fail("EXAM_SETTINGS", "Examination Settings", "Configure examination settings before approval.", "CONFIGURE_SETTINGS"));

        long sections = count("SELECT COUNT(*) FROM exam_sections WHERE exam_id = ?", examId);
        checks.add(sections > 0
                ? pass("EXAM_SECTIONS", "Examination Sections", sections + " section(s) configured.")
                : fail("EXAM_SECTIONS", "Examination Sections", "Add at least one examination section.", "CONFIGURE_SECTIONS"));

        long draftOrPublishedPapers = count(
                "SELECT COUNT(*) FROM exam_paper_snapshots WHERE exam_id = ? AND status IN ('DRAFT', 'PUBLISHED')", examId);
        checks.add(draftOrPublishedPapers > 0
                ? pass("QUESTION_PAPER", "Question Paper", "Question paper snapshot is prepared.")
                : fail("QUESTION_PAPER", "Question Paper", "Create and save a question paper before approval.", "CONFIGURE_PAPER"));

        long upcomingSchedules = count(
                "SELECT COUNT(*) FROM exam_schedules WHERE exam_id = ? AND status = 'SCHEDULED' AND end_time > CURRENT_TIMESTAMP", examId);
        checks.add(upcomingSchedules > 0
                ? pass("EXAM_SCHEDULE", "Examination Schedule", upcomingSchedules + " upcoming/active schedule(s) configured.")
                : warn("EXAM_SCHEDULE", "Examination Schedule",
                "No upcoming schedule configured yet. Approval may proceed, but an upcoming schedule is required before publication.",
                "CONFIGURE_SCHEDULE"));

        return new ExamReadinessResult(
                examId,
                ReadinessType.APPROVAL_READINESS,
                checks.stream().noneMatch(c -> c.status() == CheckStatus.FAILED),
                checks);
    }

    public ExamReadinessResult validatePublicationReadiness(UUID orgId, UUID examId) {
        List<ReadinessCheck> checks = new ArrayList<>();
        Map<String, Object> exam = loadExam(orgId, examId);
        if (exam == null) {
            checks.add(fail("EXAM_EXISTS", "Examination Exists", "Examination was not found in your organisation.", "RETURN_TO_LIST"));
            return new ExamReadinessResult(examId, ReadinessType.PUBLICATION_READINESS, false, checks);
        }

        String status = String.valueOf(exam.get("status"));
        if ("APPROVED".equals(status) || "PUBLISHED".equals(status)) {
            checks.add(pass("EXAM_APPROVED", "Approval Status", "Examination is " + status + "."));
        } else {
            checks.add(fail("EXAM_APPROVED", "Approval Status",
                    "Examination must be APPROVED before publication (current status: " + status + ").", "APPROVE_EXAM"));
        }

        long settingsCount = count("SELECT COUNT(*) FROM exam_settings WHERE exam_id = ?", examId);
        checks.add(settingsCount > 0
                ? pass("EXAM_SETTINGS", "Examination Settings", "Settings configured.")
                : fail("EXAM_SETTINGS", "Examination Settings", "Examination settings are missing.", "CONFIGURE_SETTINGS"));

        long sections = count("SELECT COUNT(*) FROM exam_sections WHERE exam_id = ?", examId);
        checks.add(sections > 0
                ? pass("EXAM_SECTIONS", "Examination Sections", sections + " section(s) configured.")
                : fail("EXAM_SECTIONS", "Examination Sections", "At least one examination section is required.", "CONFIGURE_SECTIONS"));

        // Exact mirror of PaperServiceImpl.publish(...) schedule check
        long upcomingSchedules = count(
                "SELECT COUNT(*) FROM exam_schedules WHERE exam_id = ? AND status = 'SCHEDULED' AND end_time > CURRENT_TIMESTAMP", examId);
        if (upcomingSchedules > 0) {
            checks.add(pass("EXAM_SCHEDULE_REQUIRED", "Examination Schedule",
                    upcomingSchedules + " upcoming or in-progress schedule(s) available."));
        } else {
            Timestamp lastEnd = lastScheduleEnd(examId);
            String msg = lastEnd != null
                    ? "The existing schedule ended on " + lastEnd.toInstant() + ". Add a new upcoming schedule before publication."
                    : "At least one upcoming or in-progress schedule is required before publication.";
            checks.add(fail("EXAM_SCHEDULE_REQUIRED", "Examination Schedule", msg, "CONFIGURE_SCHEDULE"));
        }

        // Paper check: draft paper required for initial publication; published paper valid once PUBLISHED
        long draftPapers = count("SELECT COUNT(*) FROM exam_paper_snapshots WHERE exam_id = ? AND status = 'DRAFT'", examId);
        long publishedPapers = count("SELECT COUNT(*) FROM exam_paper_snapshots WHERE exam_id = ? AND status = 'PUBLISHED'", examId);
        if ("PUBLISHED".equals(status) && publishedPapers > 0) {
            checks.add(pass("QUESTION_PAPER", "Question Paper", "Published question paper snapshot is active."));
        } else if (draftPapers > 0) {
            long draftItems = count("""
                    SELECT COUNT(*) FROM exam_paper_items i
                    JOIN exam_paper_snapshots s ON s.id = i.snapshot_id
                    WHERE s.exam_id = ? AND s.status = 'DRAFT'
                    """, examId);
            checks.add(draftItems > 0
                    ? pass("QUESTION_PAPER", "Question Paper", "Draft question paper contains " + draftItems + " question(s).")
                    : fail("QUESTION_PAPER", "Question Paper", "Draft question paper must contain at least one question.", "CONFIGURE_PAPER"));
        } else {
            checks.add(fail("QUESTION_PAPER", "Question Paper", "A draft question paper is required before publication.", "CONFIGURE_PAPER"));
        }

        return new ExamReadinessResult(
                examId,
                ReadinessType.PUBLICATION_READINESS,
                checks.stream().noneMatch(c -> c.status() == CheckStatus.FAILED),
                checks);
    }

    public ExamReadinessResult validateExamStartReadiness(UUID orgId, UUID examId, UUID candidateId) {
        List<ReadinessCheck> checks = new ArrayList<>();
        Map<String, Object> exam = loadExam(orgId, examId);
        if (exam == null) {
            checks.add(fail("EXAM_EXISTS", "Examination Exists", "Examination was not found.", "RETURN_TO_LIST"));
            return new ExamReadinessResult(examId, ReadinessType.EXAM_START_READINESS, false, checks);
        }

        String status = String.valueOf(exam.get("status"));
        checks.add("PUBLISHED".equals(status)
                ? pass("EXAM_PUBLISHED", "Examination Published", "Examination is published and open.")
                : fail("EXAM_PUBLISHED", "Examination Published", "Examination is not published (current status: " + status + ").", "WAIT_FOR_PUBLICATION"));

        long activeNow = count("""
                SELECT COUNT(*) FROM exam_schedules
                WHERE exam_id = ? AND status = 'SCHEDULED'
                  AND start_time <= CURRENT_TIMESTAMP AND end_time >= CURRENT_TIMESTAMP
                """, examId);
        checks.add(activeNow > 0
                ? pass("EXAM_WINDOW_ACTIVE", "Schedule Window", "Examination window is currently open.")
                : fail("EXAM_WINDOW_ACTIVE", "Schedule Window", "Examination is outside its active scheduled window.", "CHECK_SCHEDULE"));

        long publishedPaper = count("SELECT COUNT(*) FROM exam_paper_snapshots WHERE exam_id = ? AND status = 'PUBLISHED'", examId);
        checks.add(publishedPaper > 0
                ? pass("PUBLISHED_PAPER", "Published Paper", "Published question paper snapshot is available.")
                : fail("PUBLISHED_PAPER", "Published Paper", "No published question paper snapshot available.", "CONTACT_ADMIN"));

        if (candidateId != null) {
            long assigned = count(
                    "SELECT COUNT(*) FROM exam_assignments WHERE exam_id = ? AND candidate_id = ? AND assignment_status = 'ASSIGNED'",
                    examId, candidateId);
            checks.add(assigned > 0
                    ? pass("STUDENT_ASSIGNED", "Student Eligibility", "Candidate has an active assignment for this examination.")
                    : fail("STUDENT_ASSIGNED", "Student Eligibility", "You are not assigned to this examination.", "CONTACT_ADMIN"));
        } else {
            checks.add(new ReadinessCheck("STUDENT_ASSIGNED", "Student Eligibility", CheckStatus.NOT_APPLICABLE,
                    "No specific candidate context provided.", null));
        }

        return new ExamReadinessResult(
                examId,
                ReadinessType.EXAM_START_READINESS,
                checks.stream().noneMatch(c -> c.status() == CheckStatus.FAILED),
                checks);
    }

    private Map<String, Object> loadExam(UUID orgId, UUID examId) {
        List<Map<String, Object>> rows = jdbc.queryForList("""
                SELECT id, status, passing_marks, duration_minutes
                FROM examinations
                WHERE organisation_id = ? AND id = ? AND deleted_at IS NULL
                """, orgId, examId);
        return rows.isEmpty() ? null : rows.getFirst();
    }

    private Timestamp lastScheduleEnd(UUID examId) {
        try {
            return jdbc.queryForObject(
                    "SELECT MAX(end_time) FROM exam_schedules WHERE exam_id = ? AND status = 'SCHEDULED'",
                    Timestamp.class, examId);
        } catch (Exception ignored) {
            return null;
        }
    }

    private long count(String sql, Object... args) {
        try {
            Long value = jdbc.queryForObject(sql, Long.class, args);
            return value == null ? 0L : value;
        } catch (Exception ignored) {
            return 0L;
        }
    }

    private static ReadinessCheck pass(String code, String name, String msg) {
        return new ReadinessCheck(code, name, CheckStatus.PASSED, msg, null);
    }

    private static ReadinessCheck warn(String code, String name, String msg, String action) {
        return new ReadinessCheck(code, name, CheckStatus.WARNING, msg, action);
    }

    private static ReadinessCheck fail(String code, String name, String msg, String action) {
        return new ReadinessCheck(code, name, CheckStatus.FAILED, msg, action);
    }
}
