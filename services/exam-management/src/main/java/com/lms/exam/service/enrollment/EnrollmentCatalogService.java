package com.lms.exam.service.enrollment;

import com.lms.exam.application.ApiException;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class EnrollmentCatalogService implements EnrollmentCatalog {
    private final JdbcTemplate jdbc;

    public EnrollmentCatalogService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Institution createInstitution(UUID organisationId, UUID actorId, String name) {
        String normalized = validateName(name);
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO enrollment_institutions (id, organisation_id, name, created_by)
                    VALUES (?, ?, ?, ?)
                    """, id, organisationId, normalized, actorId);
        } catch (DuplicateKeyException exception) {
            throw ApiException.conflict("An institution with this name already exists");
        }
        return new Institution(id, normalized);
    }

    @Override
    public Course createCourse(UUID organisationId, UUID actorId, UUID institutionId, String name) {
        String normalized = validateName(name);
        boolean exists = Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM enrollment_institutions WHERE id = ? AND organisation_id = ?)
                """, Boolean.class, institutionId, organisationId));
        if (!exists) throw ApiException.notFound("Institution");
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO enrollment_courses (id, organisation_id, institution_id, name, created_by)
                    VALUES (?, ?, ?, ?, ?)
                    """, id, organisationId, institutionId, normalized, actorId);
        } catch (DuplicateKeyException exception) {
            throw ApiException.conflict("A course with this name already exists at this institution");
        }
        return new Course(id, institutionId, normalized);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Institution> institutions(UUID organisationId, int page, int size) {
        long offset = offset(page, size);
        return jdbc.query("""
                SELECT id, name FROM enrollment_institutions WHERE organisation_id = ?
                ORDER BY lower(name), id LIMIT ? OFFSET ?
                """, (rs, row) -> new Institution(rs.getObject("id", UUID.class), rs.getString("name")),
                organisationId, size, offset);
    }

    @Override
    @Transactional(readOnly = true)
    public List<Course> courses(UUID organisationId, UUID institutionId, int page, int size) {
        long offset = offset(page, size);
        return jdbc.query("""
                SELECT id, institution_id, name FROM enrollment_courses
                WHERE organisation_id = ? AND institution_id = ?
                ORDER BY lower(name), id LIMIT ? OFFSET ?
                """, (rs, row) -> new Course(rs.getObject("id", UUID.class),
                rs.getObject("institution_id", UUID.class), rs.getString("name")),
                organisationId, institutionId, size, offset);
    }

    private static String validateName(String name) {
        if (name == null || name.isBlank() || name.trim().length() > 150) {
            throw ApiException.badRequest("Name must contain 1 to 150 characters");
        }
        return name.trim();
    }

    private static long offset(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw ApiException.badRequest("Invalid pagination");
        return (long) page * size;
    }
}
