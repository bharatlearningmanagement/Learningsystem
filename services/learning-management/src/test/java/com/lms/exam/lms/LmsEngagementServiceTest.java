package com.lms.exam.lms;

import com.lms.exam.lms.dto.LmsDtos.InternalComponentEvidence;
import com.lms.exam.lms.dto.LmsDtos.ReviewSubmissionRequest;
import com.lms.exam.lms.entity.LmsAssignment;
import com.lms.exam.lms.entity.LmsAssignmentSubmission;
import com.lms.exam.lms.entity.LmsSupportRequest;
import com.lms.exam.lms.exception.LmsApiException;
import com.lms.exam.lms.integration.AcademicIntegrationClient;
import com.lms.exam.lms.repository.*;
import com.lms.exam.lms.security.LmsActor;
import com.lms.exam.lms.service.EnrolmentAccessGateService;
import com.lms.exam.lms.service.LmsAuditAndNotificationService;
import com.lms.exam.lms.service.LmsEngagementService;
import com.lms.exam.lms.storage.LmsStorageService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LmsEngagementServiceTest {

    @Mock LmsAnnouncementRepository announcementRepo;
    @Mock LmsActivityRepository activityRepo;
    @Mock LmsAssignmentRepository assignmentRepo;
    @Mock LmsAssignmentSubmissionRepository submissionRepo;
    @Mock LmsLearningProgressRepository progressRepo;
    @Mock LmsSupportRequestRepository supportRepo;
    @Mock LmsSupportResponseRepository supportRespRepo;
    @Mock LmsStudentAccessRepository accessRepo;
    @Mock SlmMaterialRepository slmRepo;
    @Mock SlmDispatchRepository dispatchRepo;
    @Mock LmsContentRepository contentRepo;
    @Mock LmsNotificationRepository notificationRepo;
    @Mock LmsAuditEventRepository auditRepo;
    @Mock EnrolmentAccessGateService accessGate;
    @Mock AcademicIntegrationClient academicClient;
    @Mock LmsStorageService storage;
    @Mock LmsAuditAndNotificationService audit;

    @InjectMocks LmsEngagementService service;

    @Test
    void gradingAboveMaxMarksIsRejected() {
        UUID uni = UUID.randomUUID();
        UUID asgId = UUID.randomUUID();
        UUID subId = UUID.randomUUID();
        LmsActor faculty = new LmsActor(UUID.randomUUID(), "FACULTY", uni, "Bearer f");

        LmsAssignment asg = new LmsAssignment();
        asg.setId(asgId);
        asg.setUniversityId(uni);
        asg.setTitle("Case Study 1");
        asg.setMaxMarks(new BigDecimal("20.00"));

        LmsAssignmentSubmission sub = new LmsAssignmentSubmission();
        sub.setId(subId);
        sub.setUniversityId(uni);
        sub.setAssignmentId(asgId);
        sub.setStudentId(UUID.randomUUID());

        when(submissionRepo.findByUniversityIdAndId(uni, subId)).thenReturn(Optional.of(sub));
        when(assignmentRepo.findByUniversityIdAndId(uni, asgId)).thenReturn(Optional.of(asg));

        assertThrows(LmsApiException.class,
                () -> service.reviewSubmission(faculty, subId,
                        new ReviewSubmissionRequest("GRADED", new BigDecimal("25.00"), "Over max")));
    }

    @Test
    void studentCannotReadAnotherStudentsSupportResponses() {
        UUID uni = UUID.randomUUID();
        UUID reqId = UUID.randomUUID();
        LmsActor studentB = new LmsActor(UUID.randomUUID(), "STUDENT", uni, "Bearer b");

        LmsSupportRequest req = new LmsSupportRequest();
        req.setId(reqId);
        req.setUniversityId(uni);
        req.setStudentId(UUID.randomUUID()); // different student

        when(supportRepo.findByUniversityIdAndId(uni, reqId)).thenReturn(Optional.of(req));

        assertThrows(LmsApiException.class, () -> service.listSupportResponses(studentB, reqId));
    }

    @Test
    void internalComponentEvidenceExportsGradedSubmissionsOnly() {
        UUID uni = UUID.randomUUID();
        UUID asgId = UUID.randomUUID();
        UUID subjectId = UUID.randomUUID();
        UUID semesterId = UUID.randomUUID();
        LmsActor ec = new LmsActor(UUID.randomUUID(), "EXAM_CONTROLLER", uni, "Bearer e");

        LmsAssignment asg = new LmsAssignment();
        asg.setId(asgId);
        asg.setTitle("Term Paper");
        asg.setAssignmentType("TERM_PAPER");
        asg.setMaxMarks(new BigDecimal("30.00"));
        asg.setWeightagePct(new BigDecimal("30.00"));
        asg.setSubjectId(subjectId);
        asg.setSemesterId(semesterId);
        asg.setProgrammeStructureId(UUID.randomUUID());

        LmsAssignmentSubmission graded = new LmsAssignmentSubmission();
        graded.setId(UUID.randomUUID());
        graded.setAssignmentId(asgId);
        graded.setStudentId(UUID.randomUUID());
        graded.setEnrolmentCode("IIMT-2026-099");
        graded.setInternalScore(new BigDecimal("26.50"));
        graded.setGradedAt(Instant.now());
        graded.setGradedBy(UUID.randomUUID());

        when(assignmentRepo.findByUniversityId(uni, Pageable.unpaged())).thenReturn(new PageImpl<>(List.of(asg)));
        when(submissionRepo.findByUniversityIdAndStatus(uni, "GRADED")).thenReturn(List.of(graded));

        List<InternalComponentEvidence> evidence = service.internalComponentEvidence(ec, subjectId, semesterId);
        assertEquals(1, evidence.size());
        assertEquals(new BigDecimal("26.50"), evidence.get(0).internalScore());
        assertEquals("IIMT-2026-099", evidence.get(0).enrolmentCode());
    }

    @Test
    void markAllNotificationsReadMarksUnreadRows() {
        UUID uni = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        LmsActor actor = new LmsActor(user, "STUDENT", uni, "Bearer s");
        com.lms.exam.lms.entity.LmsNotification n1 = new com.lms.exam.lms.entity.LmsNotification();
        n1.setReadFlag(false);
        com.lms.exam.lms.entity.LmsNotification n2 = new com.lms.exam.lms.entity.LmsNotification();
        n2.setReadFlag(false);
        when(notificationRepo.findByUniversityIdAndRecipientUserIdAndReadFlagFalse(uni, user)).thenReturn(List.of(n1, n2));

        int updated = service.markAllNotificationsRead(actor);
        assertEquals(2, updated);
        assertTrue(n1.isReadFlag());
        assertTrue(n2.isReadFlag());
        verify(notificationRepo).saveAll(List.of(n1, n2));
    }

    @Test
    void studentCannotViewUniversityAuditTrail() {
        LmsActor student = new LmsActor(UUID.randomUUID(), "STUDENT", UUID.randomUUID(), "Bearer s");
        assertThrows(LmsApiException.class, () -> service.listAuditEvents(student, Pageable.ofSize(20)));
    }

    @Test
    void closeAssignmentTransitionsStatusToClosed() {
        UUID uni = UUID.randomUUID();
        UUID asgId = UUID.randomUUID();
        LmsActor faculty = new LmsActor(UUID.randomUUID(), "FACULTY", uni, "Bearer f");
        LmsAssignment asg = new LmsAssignment();
        asg.setId(asgId);
        asg.setUniversityId(uni);
        asg.setTitle("Assignment 1");
        asg.setStatus("PUBLISHED");
        when(assignmentRepo.findByUniversityIdAndId(uni, asgId)).thenReturn(Optional.of(asg));
        when(assignmentRepo.save(any())).thenAnswer(inv -> inv.getArgument(0));

        LmsAssignment closed = service.closeAssignment(faculty, asgId);
        assertEquals("CLOSED", closed.getStatus());
    }
}
