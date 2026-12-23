package com.lms.exam.service.enrollment;

import com.lms.exam.application.ApiException;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional
public class EnrollmentServiceImpl implements EnrollmentService {
    private final JdbcTemplate jdbc;

    public EnrollmentServiceImpl(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public Application create(UUID organisationId, UUID studentId, Details details) {
        validate(organisationId, details);
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO student_enrollments (id, organisation_id, student_id, enrollment_number,
                        institution_id, course_id, academic_year, semester, status)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT')
                    """, id, organisationId, studentId, "ENR-" + id.toString().toUpperCase(java.util.Locale.ROOT),
                    details.institutionId(), details.courseId(), details.academicYear(), details.semester());
        } catch (DuplicateKeyException exception) {
            throw ApiException.conflict("An active enrolment already exists for this course and academic period");
        }
        Application application = get(organisationId, id, studentId);
        audit(organisationId, application, studentId, "CREATED", null, null);
        return application;
    }

    @Override
    public Application update(UUID organisationId, UUID studentId, UUID enrollmentId, long version, Details details) {
        Application current = locked(organisationId, enrollmentId, studentId, version);
        if (!List.of("DRAFT", "REJECTED").contains(current.status())) {
            throw ApiException.conflict("Only draft or rejected enrolments can be edited");
        }
        validate(organisationId, details);
        try {
            jdbc.update("""
                    UPDATE student_enrollments SET institution_id = ?, course_id = ?, academic_year = ?, semester = ?,
                        status = 'DRAFT', rejection_reason = NULL, updated_at = CURRENT_TIMESTAMP, version = version + 1
                    WHERE id = ?
                    """, details.institutionId(), details.courseId(), details.academicYear(), details.semester(),
                    enrollmentId);
        } catch (DuplicateKeyException exception) {
            throw ApiException.conflict("An active enrolment already exists for this course and academic period");
        }
        Application changed = get(organisationId, enrollmentId, studentId);
        audit(organisationId, changed, studentId, "UPDATED", current.status(), null);
        return changed;
    }

    @Override
    public Application submit(UUID organisationId, UUID studentId, UUID enrollmentId, long version) {
        Application current = locked(organisationId, enrollmentId, studentId, version);
        if (!current.status().equals("DRAFT")) throw ApiException.conflict("Only a draft enrolment can be submitted");
        jdbc.update("""
                UPDATE student_enrollments SET status = 'SUBMITTED', submitted_at = CURRENT_TIMESTAMP,
                    updated_at = CURRENT_TIMESTAMP, version = version + 1 WHERE id = ?
                """, enrollmentId);
        Application changed = get(organisationId, enrollmentId, studentId);
        audit(organisationId, changed, studentId, "SUBMITTED", current.status(), null);
        return changed;
    }

    @Override
    @Transactional(readOnly = true)
    public Application get(UUID organisationId, UUID enrollmentId, UUID studentId) {
        List<Application> found = jdbc.query("""
                SELECT * FROM student_enrollments WHERE organisation_id = ? AND id = ?
                    AND (CAST(? AS UUID) IS NULL OR student_id = ?)
                """, this::map, organisationId, enrollmentId, studentId, studentId);
        if (found.isEmpty()) throw ApiException.notFound("Enrolment");
        return found.getFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public List<Application> mine(UUID organisationId, UUID studentId, int page, int size) {
        return jdbc.query("""
                SELECT * FROM student_enrollments WHERE organisation_id = ? AND student_id = ?
                ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?
                """, this::map, organisationId, studentId, size, offset(page, size));
    }

    @Override
    @Transactional(readOnly = true)
    public List<Application> pending(UUID organisationId, UUID studentId, String enrollmentNumber, int page, int size) {
        return jdbc.query("""
                SELECT * FROM student_enrollments WHERE organisation_id = ?
                    AND status IN ('SUBMITTED', 'UNDER_REVIEW')
                    AND (CAST(? AS UUID) IS NULL OR student_id = ?)
                    AND (CAST(? AS VARCHAR) IS NULL OR enrollment_number = ?)
                ORDER BY submitted_at, id LIMIT ? OFFSET ?
                """, this::map, organisationId, studentId, studentId, enrollmentNumber, enrollmentNumber,
                size, offset(page, size));
    }

    @Override
    public Application review(UUID organisationId, UUID enrollmentId, UUID actorId, long version,
            String action, String remarks) {
        Application current = locked(organisationId, enrollmentId, null, version);
        String target = switch (action) {
            case "REVIEW" -> {
                if (!current.status().equals("SUBMITTED")) throw ApiException.conflict("Only submitted enrolments can be reviewed");
                yield "UNDER_REVIEW";
            }
            case "APPROVE" -> {
                if (!List.of("SUBMITTED", "UNDER_REVIEW").contains(current.status())) {
                    throw ApiException.conflict("Only submitted or under-review enrolments can be approved");
                }
                yield "APPROVED";
            }
            case "REJECT" -> {
                if (!List.of("SUBMITTED", "UNDER_REVIEW").contains(current.status())) {
                    throw ApiException.conflict("Only submitted enrolments can be rejected");
                }
                yield "REJECTED";
            }
            case "SUSPEND" -> {
                if (!current.status().equals("APPROVED")) throw ApiException.conflict("Only approved enrolments can be suspended");
                yield "SUSPENDED";
            }
            case "REVOKE" -> {
                if (!List.of("APPROVED", "SUSPENDED").contains(current.status())) {
                    throw ApiException.conflict("Only approved or suspended enrolments can be revoked");
                }
                yield "REVOKED";
            }
            default -> throw ApiException.badRequest("Unsupported review action");
        };
        if (actorId.equals(current.studentId())) throw ApiException.conflict("Students cannot review their own enrolment");
        if (!List.of("REVIEW", "APPROVE").contains(action) && (remarks == null || remarks.isBlank())) {
            throw ApiException.badRequest("A reason is required");
        }
        if (remarks != null && remarks.length() > 2000) throw ApiException.badRequest("Remarks are too long");
        if (target.equals("APPROVED")) {
            jdbc.update("""
                    UPDATE student_enrollments SET status = ?, approved_at = CURRENT_TIMESTAMP, approved_by = ?,
                        rejection_reason = NULL, updated_at = CURRENT_TIMESTAMP, version = version + 1 WHERE id = ?
                    """, target, actorId, enrollmentId);
        } else {
            jdbc.update("""
                    UPDATE student_enrollments SET status = ?, rejection_reason = ?,
                        updated_at = CURRENT_TIMESTAMP, version = version + 1 WHERE id = ?
                    """, target, target.equals("REJECTED") ? remarks.trim() : null, enrollmentId);
        }
        Application changed = get(organisationId, enrollmentId, null);
        audit(organisationId, changed, actorId, action, current.status(), remarks);
        return changed;
    }

    @Override
    @Transactional(readOnly = true)
    public List<History> history(UUID organisationId, UUID enrollmentId, UUID studentId, int page, int size) {
        get(organisationId, enrollmentId, studentId);
        return jdbc.query("""
                SELECT * FROM enrollment_audit_logs WHERE organisation_id = ? AND enrollment_id = ?
                ORDER BY occurred_at DESC, id DESC LIMIT ? OFFSET ?
                """, (rs, row) -> new History(rs.getObject("id", UUID.class), rs.getObject("actor_id", UUID.class),
                rs.getString("action"), rs.getString("previous_status"), rs.getString("new_status"),
                rs.getString("remarks"), instant(rs, "occurred_at")), organisationId, enrollmentId, size,
                offset(page, size));
    }

    private Application locked(UUID organisationId, UUID enrollmentId, UUID studentId, long version) {
        List<Application> found = jdbc.query("""
                SELECT * FROM student_enrollments WHERE organisation_id = ? AND id = ?
                    AND (CAST(? AS UUID) IS NULL OR student_id = ?) FOR UPDATE
                """, this::map, organisationId, enrollmentId, studentId, studentId);
        if (found.isEmpty()) throw ApiException.notFound("Enrolment");
        Application current = found.getFirst();
        if (current.version() != version) throw ApiException.conflict("Enrolment has changed; reload and try again");
        return current;
    }

    private void validate(UUID organisationId, Details details) {
        if (details == null || details.institutionId() == null || details.courseId() == null
                || details.academicYear() == null || !details.academicYear().matches("[0-9]{4}-[0-9]{4}")
                || details.semester() < 1 || details.semester() > 30) {
            throw ApiException.badRequest("Provide an institution, course, academic year (YYYY-YYYY), and semester");
        }
        int first = Integer.parseInt(details.academicYear().substring(0, 4));
        int second = Integer.parseInt(details.academicYear().substring(5));
        if (second != first + 1) throw ApiException.badRequest("Academic year must contain consecutive years");
        boolean exists = Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (SELECT 1 FROM enrollment_courses
                    WHERE organisation_id = ? AND institution_id = ? AND id = ?)
                """, Boolean.class, organisationId, details.institutionId(), details.courseId()));
        if (!exists) throw ApiException.notFound("Course");
    }

    private void audit(UUID organisationId, Application application, UUID actorId, String action,
            String previousStatus, String remarks) {
        jdbc.update("""
                INSERT INTO enrollment_audit_logs (id, enrollment_id, organisation_id, student_id, actor_id,
                    action, previous_status, new_status, remarks) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), application.id(), organisationId, application.studentId(), actorId,
                action, previousStatus, application.status(), remarks);
    }

    private Application map(ResultSet rs, int row) throws SQLException {
        return new Application(rs.getObject("id", UUID.class), rs.getObject("student_id", UUID.class),
                rs.getString("enrollment_number"), rs.getObject("institution_id", UUID.class),
                rs.getObject("course_id", UUID.class), rs.getString("academic_year"), rs.getInt("semester"),
                rs.getString("status"), instant(rs, "submitted_at"), instant(rs, "approved_at"),
                rs.getObject("approved_by", UUID.class), rs.getString("rejection_reason"),
                instant(rs, "created_at"), instant(rs, "updated_at"), rs.getLong("version"));
    }

    private static Instant instant(ResultSet rs, String column) throws SQLException {
        Timestamp timestamp = rs.getTimestamp(column);
        return timestamp == null ? null : timestamp.toInstant();
    }

    private static long offset(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw ApiException.badRequest("Invalid pagination");
        return (long) page * size;
    }
}
