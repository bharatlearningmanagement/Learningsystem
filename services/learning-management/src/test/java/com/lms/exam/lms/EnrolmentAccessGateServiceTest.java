package com.lms.exam.lms;

import com.lms.exam.lms.dto.LmsDtos.StudentAccessSummary;
import com.lms.exam.lms.entity.LmsStudentAccess;
import com.lms.exam.lms.exception.LmsApiException;
import com.lms.exam.lms.integration.AcademicIntegrationClient;
import com.lms.exam.lms.integration.AcademicIntegrationClient.MappedSubject;
import com.lms.exam.lms.integration.AcademicIntegrationClient.StudentEnrolmentSnapshot;
import com.lms.exam.lms.repository.LmsStudentAccessRepository;
import com.lms.exam.lms.security.LmsActor;
import com.lms.exam.lms.service.EnrolmentAccessGateService;
import com.lms.exam.lms.service.LmsAuditAndNotificationService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EnrolmentAccessGateServiceTest {

    @Mock AcademicIntegrationClient academicClient;
    @Mock LmsStudentAccessRepository accessRepo;
    @Mock LmsAuditAndNotificationService audit;
    @InjectMocks EnrolmentAccessGateService service;

    @Test
    void activeEnrolmentGrantsLmsAccessWithMappedSubjects() {
        UUID uni = UUID.randomUUID();
        UUID student = UUID.randomUUID();
        UUID enrId = UUID.randomUUID();
        UUID structId = UUID.randomUUID();
        UUID semId = UUID.randomUUID();
        UUID subId = UUID.randomUUID();
        LmsActor actor = new LmsActor(student, "STUDENT", uni, "Bearer x");

        when(academicClient.fetchMyEnrolments("Bearer x", uni)).thenReturn(List.of(
                new StudentEnrolmentSnapshot(enrId, student, "IIMT-2026-001", uni, "IIMT", null, null,
                        null, null, null, "MBA", structId, "2026-27", 1, semId, "Sem 1", "ACTIVE")));
        when(accessRepo.findByUniversityIdAndStudentIdAndEnrolmentId(uni, student, enrId)).thenReturn(Optional.empty());
        when(academicClient.fetchMappedSubjects(structId, semId, "Bearer x", uni)).thenReturn(List.of(
                new MappedSubject(UUID.randomUUID(), subId, "MBA101", "Management", "CORE", 4, true, semId, "Sem 1")));

        StudentAccessSummary res = service.requireEligibleStudent(actor);
        assertTrue(res.eligible());
        assertEquals("IIMT-2026-001", res.enrolmentCode());
        assertDoesNotThrow(() -> service.requireAssignedSubject(res, subId));
        assertThrows(LmsApiException.class, () -> service.requireAssignedSubject(res, UUID.randomUUID()));
    }

    @Test
    void missingOrSuspendedEnrolmentDeniesAccess() {
        UUID uni = UUID.randomUUID();
        UUID student = UUID.randomUUID();
        LmsActor actor = new LmsActor(student, "STUDENT", uni, "Bearer x");

        when(academicClient.fetchMyEnrolments("Bearer x", uni)).thenReturn(List.of());
        assertThrows(LmsApiException.class, () -> service.requireEligibleStudent(actor));

        when(academicClient.fetchMyEnrolments("Bearer x", uni)).thenReturn(List.of(
                new StudentEnrolmentSnapshot(UUID.randomUUID(), student, "IIMT-2", uni, "IIMT", null, null,
                        null, null, null, "MBA", UUID.randomUUID(), "2026-27", 1, UUID.randomUUID(), "Sem 1", "SUSPENDED")));
        assertThrows(LmsApiException.class, () -> service.requireEligibleStudent(actor));
    }

    @Test
    void holdOverrideBlocksEvenActiveEnrolment() {
        UUID uni = UUID.randomUUID();
        UUID student = UUID.randomUUID();
        UUID enrId = UUID.randomUUID();
        LmsActor actor = new LmsActor(student, "STUDENT", uni, "Bearer x");

        when(academicClient.fetchMyEnrolments("Bearer x", uni)).thenReturn(List.of(
                new StudentEnrolmentSnapshot(enrId, student, "IIMT-3", uni, "IIMT", null, null,
                        null, null, null, "MBA", UUID.randomUUID(), "2026-27", 1, UUID.randomUUID(), "Sem 1", "ACTIVE")));
        LmsStudentAccess hold = new LmsStudentAccess();
        hold.setAccessStatus("HOLD");
        hold.setHoldReason("Fee verification pending");
        when(accessRepo.findByUniversityIdAndStudentIdAndEnrolmentId(uni, student, enrId)).thenReturn(Optional.of(hold));

        StudentAccessSummary res = service.evaluateStudentAccess(actor);
        assertFalse(res.eligible());
        assertEquals("HOLD", res.accessStatus());
    }
}
