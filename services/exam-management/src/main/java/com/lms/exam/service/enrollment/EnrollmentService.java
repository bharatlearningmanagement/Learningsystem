package com.lms.exam.service.enrollment;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public interface EnrollmentService {
    record Application(UUID id, UUID studentId, String enrollmentNumber, UUID institutionId, UUID courseId,
            String academicYear, int semester, String status, Instant submittedAt, Instant approvedAt,
            UUID approvedBy, String rejectionReason, Instant createdAt, Instant updatedAt, long version) {}
    record History(UUID id, UUID actorId, String action, String previousStatus, String newStatus,
            String remarks, Instant occurredAt) {}
    record Details(UUID institutionId, UUID courseId, String academicYear, int semester) {}

    Application create(UUID organisationId, UUID studentId, Details details);
    Application update(UUID organisationId, UUID studentId, UUID enrollmentId, long version, Details details);
    Application submit(UUID organisationId, UUID studentId, UUID enrollmentId, long version);
    Application get(UUID organisationId, UUID enrollmentId, UUID studentId);
    List<Application> mine(UUID organisationId, UUID studentId, int page, int size);
    List<Application> pending(UUID organisationId, UUID studentId, String enrollmentNumber, int page, int size);
    Application review(UUID organisationId, UUID enrollmentId, UUID actorId, long version, String action, String remarks);
    List<History> history(UUID organisationId, UUID enrollmentId, UUID studentId, int page, int size);
}
