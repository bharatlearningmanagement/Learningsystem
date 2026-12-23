package com.lms.exam.service.proctoring.security;

import com.lms.exam.application.ApiException;
import com.lms.exam.service.proctoring.configuration.ExamEntryValidationService;
import com.lms.exam.service.proctoring.configuration.ProctoringPolicyService;
import com.lms.exam.service.proctoring.security.SecureExamSessionService.ScreenShareEvent;
import com.lms.exam.service.proctoring.security.SecureExamSessionService.SecuritySessionStatus;
import com.lms.exam.service.proctoring.security.SecureExamSessionService.SecuritySessionView;
import com.lms.exam.service.proctoring.security.SecureExamSessionService.TerminationRecordView;
import com.lms.exam.service.proctoring.security.SecureExamSessionService.TerminationTrigger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SecureExamSessionServiceTest {

    @Mock
    private JdbcTemplate jdbc;

    @Mock
    private ExamEntryValidationService entryValidation;

    @Mock
    private ProctoringPolicyService policyService;

    @Test
    @SuppressWarnings("unchecked")
    void terminateAttemptIsIdempotentWhenRecordAlreadyExists() {
        SecureExamSessionServiceImpl service = new SecureExamSessionServiceImpl(jdbc, entryValidation, policyService);
        UUID orgId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();
        UUID attemptId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID actorId = UUID.randomUUID();

        TerminationRecordView existing = new TerminationRecordView(
                UUID.randomUUID(), examId, attemptId, studentId,
                TerminationTrigger.PROCTOR_TERMINATION.name(), "Already terminated",
                5, actorId, Instant.now(), "NONE");

        when(jdbc.query(anyString(), any(RowMapper.class), eq(attemptId))).thenReturn(List.of(existing));

        TerminationRecordView result = service.terminateAttempt(
                orgId, attemptId, actorId, "PROCTOR",
                TerminationTrigger.ADMIN_TERMINATION, "Duplicate call");

        assertEquals(existing.id(), result.id());
        assertEquals(5, result.answersPreservedCount());
    }

    @Test
    @SuppressWarnings("unchecked")
    void terminatedSessionCannotBeVerifiedOrRestarted() {
        SecureExamSessionServiceImpl service = new SecureExamSessionServiceImpl(jdbc, entryValidation, policyService);
        UUID orgId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();

        SecuritySessionView terminated = new SecuritySessionView(
                UUID.randomUUID(), examId, UUID.randomUUID(), studentId, UUID.randomUUID(),
                SecuritySessionStatus.TERMINATED,
                true, true, true, true, true, true, true, true, true, false,
                1, 2, "Critical violation", Instant.now(), Instant.now(), Instant.now(), Instant.now(), 1L);

        when(jdbc.query(anyString(), any(RowMapper.class), eq(orgId), eq(examId), eq(studentId)))
                .thenReturn(List.of(terminated));

        assertThrows(ApiException.class, () -> service.verifyReadiness(orgId, examId, studentId));
        assertThrows(ApiException.class, () -> service.startScreenShare(orgId, examId, studentId, "monitor"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void screenShareStopLocksSessionAndRecordsEvent() {
        SecureExamSessionServiceImpl service = new SecureExamSessionServiceImpl(jdbc, entryValidation, policyService);
        UUID orgId = UUID.randomUUID();
        UUID examId = UUID.randomUUID();
        UUID studentId = UUID.randomUUID();
        UUID sessionId = UUID.randomUUID();
        UUID shareId = UUID.randomUUID();

        SecuritySessionView active = new SecuritySessionView(
                sessionId, examId, UUID.randomUUID(), studentId, UUID.randomUUID(),
                SecuritySessionStatus.IN_PROGRESS,
                true, true, true, true, true, true, true, true, true, true,
                0, 0, null, null, Instant.now(), Instant.now(), null, 1L);

        SecuritySessionView locked = new SecuritySessionView(
                sessionId, examId, active.attemptId(), studentId, active.universityId(),
                SecuritySessionStatus.LOCKED,
                true, true, true, true, true, true, true, true, true, false,
                0, 1, "Track ended unexpectedly", Instant.now(), Instant.now(), Instant.now(), null, 2L);

        when(jdbc.query(anyString(), any(RowMapper.class), eq(orgId), eq(examId), eq(studentId)))
                .thenReturn(List.of(active));
        when(jdbc.queryForObject(anyString(), any(RowMapper.class), eq(sessionId)))
                .thenReturn(locked);

        SecuritySessionView result = service.recordScreenShareEvent(
                orgId, examId, studentId, shareId, ScreenShareEvent.STOPPED, "Track ended unexpectedly");

        assertEquals(SecuritySessionStatus.LOCKED, result.status());
        assertEquals(1, result.violationCount());
    }
}
