package com.lms.exam.service;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ExaminationReadinessServiceTest {

    @Test
    void approvalReadinessAllowsMissingScheduleAsWarning() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID orgId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();

        when(jdbc.queryForList(contains("FROM examinations"), eq(orgId), eq(examId)))
                .thenReturn(List.of(Map.of("id", examId, "status", "DRAFT")));
        when(jdbc.queryForObject(contains("FROM exam_settings"), eq(Long.class), any())).thenReturn(1L);
        when(jdbc.queryForObject(contains("FROM exam_sections"), eq(Long.class), any())).thenReturn(2L);
        when(jdbc.queryForObject(contains("FROM exam_paper_snapshots"), eq(Long.class), any())).thenReturn(1L);
        when(jdbc.queryForObject(contains("FROM exam_schedules"), eq(Long.class), any())).thenReturn(0L);

        ExaminationReadinessService service = new ExaminationReadinessService(jdbc);
        var result = service.validateApprovalReadiness(orgId, examId);

        assertTrue(result.ready());
        assertEquals(ExaminationReadinessService.ReadinessType.APPROVAL_READINESS, result.readinessType());
        assertTrue(result.checks().stream().anyMatch(c ->
                "EXAM_SCHEDULE".equals(c.code())
                        && c.status() == ExaminationReadinessService.CheckStatus.WARNING));
    }

    @Test
    void publicationReadinessFailsWithActionableMessageWhenScheduleExpired() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID orgId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();
        Instant expired = Instant.parse("2026-12-23T18:26:00Z");

        when(jdbc.queryForList(contains("FROM examinations"), eq(orgId), eq(examId)))
                .thenReturn(List.of(Map.of("id", examId, "status", "APPROVED")));
        when(jdbc.queryForObject(contains("FROM exam_settings"), eq(Long.class), any())).thenReturn(1L);
        when(jdbc.queryForObject(contains("FROM exam_sections"), eq(Long.class), any())).thenReturn(1L);
        when(jdbc.queryForObject(contains("FROM exam_schedules WHERE exam_id = ? AND status = 'SCHEDULED' AND end_time"), eq(Long.class), any()))
                .thenReturn(0L);
        when(jdbc.queryForObject(contains("MAX(end_time)"), eq(Timestamp.class), any()))
                .thenReturn(Timestamp.from(expired));
        when(jdbc.queryForObject(contains("status = 'DRAFT'"), eq(Long.class), any())).thenReturn(1L);
        when(jdbc.queryForObject(contains("status = 'PUBLISHED'"), eq(Long.class), any())).thenReturn(0L);
        when(jdbc.queryForObject(contains("FROM exam_paper_items"), eq(Long.class), any())).thenReturn(5L);

        ExaminationReadinessService service = new ExaminationReadinessService(jdbc);
        var result = service.validatePublicationReadiness(orgId, examId);

        assertFalse(result.ready());
        var sched = result.checks().stream()
                .filter(c -> "EXAM_SCHEDULE_REQUIRED".equals(c.code()))
                .findFirst().orElseThrow();
        assertEquals(ExaminationReadinessService.CheckStatus.FAILED, sched.status());
        assertEquals("CONFIGURE_SCHEDULE", sched.requiredAction());
        assertTrue(sched.message().contains("2026-12-23T18:26:00Z"));
    }

    @Test
    void examStartReadinessChecksPublishedWindowAndCandidateAssignment() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID orgId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();

        when(jdbc.queryForList(contains("FROM examinations"), eq(orgId), eq(examId)))
                .thenReturn(List.of(Map.of("id", examId, "status", "PUBLISHED")));
        when(jdbc.queryForObject(contains("FROM exam_schedules"), eq(Long.class), any())).thenReturn(1L);
        when(jdbc.queryForObject(contains("FROM exam_paper_snapshots"), eq(Long.class), any())).thenReturn(1L);
        when(jdbc.queryForObject(contains("FROM exam_assignments"), eq(Long.class), any(), any())).thenReturn(0L);

        ExaminationReadinessService service = new ExaminationReadinessService(jdbc);
        var result = service.validateExamStartReadiness(orgId, examId, studentId);

        assertFalse(result.ready());
        assertTrue(result.checks().stream().anyMatch(c ->
                "STUDENT_ASSIGNED".equals(c.code())
                        && c.status() == ExaminationReadinessService.CheckStatus.FAILED));
    }
}
