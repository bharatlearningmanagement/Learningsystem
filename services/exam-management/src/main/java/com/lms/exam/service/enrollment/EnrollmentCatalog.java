package com.lms.exam.service.enrollment;

import java.util.List;
import java.util.UUID;

public interface EnrollmentCatalog {
    record Institution(UUID id, String name) {}
    record Course(UUID id, UUID institutionId, String name) {}

    Institution createInstitution(UUID organisationId, UUID actorId, String name);

    Course createCourse(UUID organisationId, UUID actorId, UUID institutionId, String name);

    List<Institution> institutions(UUID organisationId, int page, int size);

    List<Course> courses(UUID organisationId, UUID institutionId, int page, int size);
}
