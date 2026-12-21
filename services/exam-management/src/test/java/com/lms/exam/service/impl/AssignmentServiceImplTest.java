package com.lms.exam.service.impl;

import com.lms.exam.domain.AssignmentStatus;
import com.lms.exam.domain.ExamStatus;
import com.lms.exam.entity.ExamAssignment;
import com.lms.exam.entity.Examination;
import com.lms.exam.repository.ExamAssignmentHistoryRepository;
import com.lms.exam.repository.ExamAuditLogRepository;
import com.lms.exam.repository.ExamAssignmentRepository;
import com.lms.exam.repository.ExaminationRepository;
import com.lms.exam.repository.OutboxEventRepository;
import com.lms.exam.repository.ExamSettingsRepository;
import com.lms.exam.service.CandidateEligibilityVerifier;
import com.lms.exam.service.CandidateGroupMemberProvider;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import com.lms.exam.service.ExamAccessPolicy;
import com.lms.exam.repository.ExamExaminerDelegationRepository;

@ExtendWith(MockitoExtension.class)
class AssignmentServiceImplTest {
    @Mock
    private ExamAssignmentRepository assignments;
    @Mock
    private ExamAssignmentHistoryRepository history;
    @Mock
    private ExamAuditLogRepository auditLogs;
    @Mock
    private ExaminationRepository examinations;
    @Mock
    private CandidateEligibilityVerifier candidateVerifier;
    @Mock
    private CandidateGroupMemberProvider candidateGroupMemberProvider;
    @Mock
    private ExamSettingsRepository settings;
    @Mock
    private OutboxEventRepository outbox;

    private AssignmentServiceImpl service;

    private final UUID organisationId = UUID.randomUUID();
    private final UUID examId = UUID.randomUUID();
    private final UUID actorId = UUID.randomUUID();
    private final UUID correlationId = UUID.randomUUID();

    @BeforeEach
    void createService() {
        service = new AssignmentServiceImpl(assignments, history, auditLogs, examinations,
                candidateVerifier, candidateGroupMemberProvider,
                settings, outbox, new ObjectMapper(),
                new ExamAccessPolicy(mock(ExamExaminerDelegationRepository.class)));
    }

    @BeforeEach
    void setUp() {
        Examination exam = mock(Examination.class);
        when(exam.getStatus()).thenReturn(ExamStatus.APPROVED);
        when(exam.getCreatedBy()).thenReturn(actorId);
        when(examinations.findByIdAndOrganisationId(examId, organisationId))
                .thenReturn(Optional.of(exam));
        com.lms.exam.entity.ExamSettings examSettings = mock(com.lms.exam.entity.ExamSettings.class);
        org.mockito.Mockito.lenient().when(examSettings.getMaxAttempts()).thenReturn(3);
        org.mockito.Mockito.lenient().when(settings.findByExamId(examId))
                .thenReturn(Optional.of(examSettings));
    }

    @Test
    void bulkAssignPersistsEligibleCandidatesAndReportsPerCandidateRejections() {
        UUID eligibleId = UUID.randomUUID();
        UUID alreadyAssignedId = UUID.randomUUID();
        UUID ineligibleId = UUID.randomUUID();
        when(candidateVerifier.isEligible(eligibleId, "token")).thenReturn(true);
        when(candidateVerifier.isEligible(alreadyAssignedId, "token")).thenReturn(true);
        when(candidateVerifier.isEligible(ineligibleId, "token")).thenReturn(false);
        when(assignments.existsByExamIdAndCandidateIdAndStatus(
                eq(examId), any(UUID.class), eq(AssignmentStatus.ASSIGNED))).thenReturn(false);
        when(assignments.existsByExamIdAndCandidateIdAndStatus(
                examId, alreadyAssignedId, AssignmentStatus.ASSIGNED)).thenReturn(true);
        when(assignments.saveAll(org.mockito.ArgumentMatchers.<Iterable<com.lms.exam.entity.ExamAssignment>>any()))
                .thenAnswer(invocation -> {
                    Iterable<com.lms.exam.entity.ExamAssignment> input = invocation.getArgument(0);
                    List<com.lms.exam.entity.ExamAssignment> saved = new ArrayList<>();
                    input.forEach(saved::add);
                    return saved;
                });

        var result = service.bulkAssign(organisationId, examId, actorId, false,
                List.of(eligibleId, alreadyAssignedId, ineligibleId, alreadyAssignedId), 2, "token", correlationId);

        assertThat(result.assigned()).hasSize(1);
        assertThat(result.assigned().get(0).getCandidateId()).isEqualTo(eligibleId);
        assertThat(result.rejected()).hasSize(3);
        assertThat(result.rejected()).extracting("reason").contains(
                "Candidate already has an active assignment for this examination",
                "Candidate does not exist or is not eligible",
                "Candidate appears more than once in this request");
        verify(history).saveAll(any());
        verify(outbox).saveAll(any());
        verify(assignments).flush();
    }

    @Test
    void bulkAssignDoesNotPersistWhenEveryCandidateIsRejected() {
        UUID ineligibleId = UUID.randomUUID();
        when(candidateVerifier.isEligible(ineligibleId, "token")).thenReturn(false);

        var result = service.bulkAssign(organisationId, examId, actorId, false,
                List.of(ineligibleId), 1, "token", correlationId);

        assertThat(result.assigned()).isEmpty();
        assertThat(result.rejected()).hasSize(1);
        verify(assignments, never()).saveAll(any());
        verify(history, never()).saveAll(any());
        verify(outbox, never()).saveAll(any());
    }

    @Test
    void groupAssignmentExpandsMembersAndUsesBulkValidation() {
        UUID groupId = UUID.randomUUID();
        UUID candidateId = UUID.randomUUID();
        when(candidateGroupMemberProvider.members(groupId, "token")).thenReturn(List.of(candidateId));
        when(assignments.existsByExamIdAndCandidateIdAndStatus(
                examId, candidateId, AssignmentStatus.ASSIGNED)).thenReturn(false);
        when(assignments.saveAll(org.mockito.ArgumentMatchers.<Iterable<com.lms.exam.entity.ExamAssignment>>any()))
                .thenAnswer(invocation -> {
                    List<com.lms.exam.entity.ExamAssignment> saved = new ArrayList<>();
                    ((Iterable<com.lms.exam.entity.ExamAssignment>) invocation.getArgument(0)).forEach(saved::add);
                    return saved;
                });

        var result = service.assignGroup(organisationId, examId, actorId, false,
                groupId, 2, "token", correlationId);

        assertThat(result.assigned()).hasSize(1);
        assertThat(result.assigned().getFirst().getCandidateId()).isEqualTo(candidateId);
        verify(candidateVerifier, never()).isEligible(candidateId, "token");
        verify(history).saveAll(any());
        verify(outbox).saveAll(any());
    }

    @Test
    void assignmentCannotExceedConfiguredAttemptLimit() {
        com.lms.exam.entity.ExamSettings oneAttempt = mock(com.lms.exam.entity.ExamSettings.class);
        when(oneAttempt.getMaxAttempts()).thenReturn(1);
        when(settings.findByExamId(examId)).thenReturn(Optional.of(oneAttempt));

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                        service.bulkAssign(organisationId, examId, actorId, false,
                                List.of(UUID.randomUUID()), 2, "token", correlationId))
                .isInstanceOf(com.lms.exam.application.ApiException.class)
                .hasMessageContaining("configured maximum");
        verify(candidateVerifier, never()).isEligible(any(), any());
    }

    @Test
    void cancellationRecordsAssignmentHistoryAndAudit() {
        UUID assignmentId = UUID.randomUUID();
        ExamAssignment assignment = ExamAssignment.create(examId, UUID.randomUUID(), 1, actorId);
        when(assignments.findByIdAndExamId(assignmentId, examId)).thenReturn(Optional.of(assignment));

        ExamAssignment cancelled = service.cancel(organisationId, examId, assignmentId, actorId,
                false, correlationId, "Candidate request");

        assertThat(cancelled.getStatus()).isEqualTo(AssignmentStatus.CANCELLED);
        verify(history).save(any());
        verify(auditLogs).save(any());
        assertThatThrownBy(() -> service.cancel(organisationId, examId, assignmentId, actorId,
                false, correlationId, "Duplicate cancellation"))
                .isInstanceOf(com.lms.exam.application.ApiException.class)
                .hasMessageContaining("Only active candidate assignments");
    }

}
