package com.lms.exam.service.academic;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class WorkflowReadinessServiceTest {

    @Test
    void universityReadinessFlagsMissingPrerequisites() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);

        WorkflowReadinessService service = new WorkflowReadinessService(jdbc);
        var result = service.evaluateUniversityReadiness(UUID.randomUUID(), UUID.randomUUID());

        assertFalse(result.ready());
        assertEquals("INCOMPLETE", result.currentStage());
        assertFalse(result.missingPrerequisites().isEmpty());
    }

    @Test
    void examReadinessReturnsReadyWhenAllPrerequisitesPass() {
        JdbcTemplate jdbc = mock(JdbcTemplate.class);
        UUID orgId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();
        when(jdbc.queryForList(anyString(), eq(orgId), eq(examId)))
                .thenReturn(List.of(Map.of("status", "APPROVED", "passing_marks", 40, "duration_minutes", 120)));
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(2L);

        WorkflowReadinessService service = new WorkflowReadinessService(jdbc);
        var result = service.evaluateExaminationReadiness(orgId, examId);

        assertTrue(result.ready());
        assertEquals("Publish Examination", result.recommendedNextAction());
    }
}
