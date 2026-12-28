package com.lms.exam.service.academic;


import com.lms.exam.config.DomainConfigurationProperties;
import com.lms.exam.application.ApiException;
import com.lms.exam.bean.request.academic.StudentEnrolmentRequests.CreateEnrolmentRequest;
import com.lms.exam.bean.request.academic.StudentEnrolmentRequests.EnrolmentStatusRequest;
import com.lms.exam.bean.request.academic.StudentEnrolmentRequests.PromoteRequest;
import com.lms.exam.bean.request.academic.StudentEnrolmentRequests.UpdateBacklogsRequest;
import com.lms.exam.bean.response.academic.StudentEnrolmentResponses.EligibilityResponse;
import com.lms.exam.bean.response.academic.StudentEnrolmentResponses.ProgressionEntryResponse;
import com.lms.exam.bean.response.academic.StudentEnrolmentResponses.StudentEnrolmentResponse;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@Transactional
public class StudentEnrolmentServiceImpl implements StudentEnrolmentService {
    private static final String ENROLMENT_SELECT = """
            SELECT se.*,
                   u.code AS university_code, u.name AS university_name,
                   o.department_id, d.name AS department_name,
                   dg.id AS degree_id, dg.code AS degree_code, dg.name AS degree_name,
                   o.programme_id, p.code AS programme_code, p.name AS programme_name,
                   o.specialisation_id, sp.name AS specialisation_name,
                   ps.structure_version, ps.total_duration_years,
                   ses.session_code AS admission_session_code,
                   sem.semester_number AS current_semester_number,
                   sem.semester_name AS current_semester_name,
                   pp.phase_name AS current_phase_name
            FROM student_enrolments se
            JOIN universities u ON u.id = se.university_id AND u.organisation_id = se.organisation_id
            JOIN programme_offerings o ON o.id = se.programme_offering_id AND o.organisation_id = se.organisation_id
            JOIN academic_departments d ON d.id = o.department_id AND d.organisation_id = se.organisation_id
            JOIN programmes p ON p.id = o.programme_id AND p.organisation_id = se.organisation_id
            JOIN degrees dg ON dg.id = p.degree_id AND dg.organisation_id = se.organisation_id
            LEFT JOIN specialisations sp ON sp.id = o.specialisation_id AND sp.organisation_id = se.organisation_id
            JOIN programme_structures ps ON ps.id = se.programme_structure_id AND ps.organisation_id = se.organisation_id
            JOIN academic_sessions ses ON ses.id = se.admission_session_id AND ses.organisation_id = se.organisation_id
            JOIN semesters sem ON sem.id = se.current_semester_id AND sem.structure_id = se.programme_structure_id
            LEFT JOIN programme_phases pp ON pp.id = sem.phase_id AND pp.organisation_id = se.organisation_id
            """;

    private final JdbcTemplate jdbc;

    public StudentEnrolmentServiceImpl(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public StudentEnrolmentResponse enrol(UUID orgId, UUID actorId, CreateEnrolmentRequest req) {
        // Validate offering belongs to university and is active
        List<String[]> meta = jdbc.query("""
                SELECT dg.code AS degree_code, ps.total_duration_years
                FROM programme_offerings o
                JOIN programmes p ON p.id = o.programme_id AND p.organisation_id = o.organisation_id
                JOIN degrees dg ON dg.id = p.degree_id AND dg.organisation_id = o.organisation_id
                JOIN programme_structures ps ON ps.programme_offering_id = o.id AND ps.organisation_id = o.organisation_id
                WHERE o.organisation_id = ? AND o.university_id = ? AND o.id = ?
                  AND ps.id = ? AND o.status = 'ACTIVE' AND ps.status = 'ACTIVE'
                """, (rs, row) -> new String[]{
                rs.getString("degree_code"), String.valueOf(rs.getInt("total_duration_years"))},
                orgId, req.universityId(), req.programmeOfferingId(), req.programmeStructureId());
        if (meta.isEmpty()) {
            throw ApiException.badRequest("Active programme offering and structure must belong to the selected university");
        }
        String degreeCode = meta.getFirst()[0];
        int totalYears = Integer.parseInt(meta.getFirst()[1]);

        boolean sessionValid = Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM academic_sessions
                    WHERE organisation_id = ? AND university_id = ? AND id = ? AND status = 'ACTIVE'
                )
                """, Boolean.class, orgId, req.universityId(), req.admissionSessionId()));
        if (!sessionValid) {
            throw ApiException.badRequest("Active admission session must belong to the selected university");
        }

        UUID semesterId = req.initialSemesterId();
        Integer yearNumber;
        if (semesterId == null) {
            var first = jdbc.query("""
                    SELECT id, academic_year_number FROM semesters
                    WHERE organisation_id = ? AND structure_id = ? AND status = 'ACTIVE'
                    ORDER BY semester_number ASC LIMIT 1
                    """, (rs, row) -> new Object[]{rs.getObject("id", UUID.class), rs.getInt("academic_year_number")},
                    orgId, req.programmeStructureId());
            if (first.isEmpty()) {
                throw ApiException.badRequest("Selected programme structure has no generated semesters yet");
            }
            semesterId = (UUID) first.getFirst()[0];
            yearNumber = (Integer) first.getFirst()[1];
        } else {
            var chosen = jdbc.query("""
                    SELECT academic_year_number FROM semesters
                    WHERE organisation_id = ? AND structure_id = ? AND id = ? AND status = 'ACTIVE'
                    """, (rs, row) -> rs.getInt("academic_year_number"),
                    orgId, req.programmeStructureId(), semesterId);
            if (chosen.isEmpty()) {
                throw ApiException.badRequest("Initial semester must belong to the selected programme structure");
            }
            yearNumber = chosen.getFirst();
        }

        LocalDate expectedCompletion = req.expectedCompletionDate() != null
                ? req.expectedCompletionDate()
                : req.admissionDate().plusYears(totalYears);
        if (expectedCompletion.isBefore(req.admissionDate())) {
            throw ApiException.badRequest("Expected completion date must not be before admission date");
        }

        Long seq = jdbc.queryForObject("SELECT nextval('student_enrolment_code_seq')", Long.class);
        String sanitizedDegree = degreeCode.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
        if (sanitizedDegree.length() > 10) sanitizedDegree = sanitizedDegree.substring(0, 10);
        String enrolmentCode = "ENR-" + req.admissionDate().getYear() + "-" + sanitizedDegree + "-"
                + String.format(Locale.ROOT, "%06d", seq == null ? 1 : seq);

        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO student_enrolments (
                        id, organisation_id, student_id, enrolment_code, university_id,
                        programme_offering_id, programme_structure_id, admission_session_id,
                        admission_date, current_academic_year, current_semester_id,
                        expected_completion_date, backlog_count, enrolment_status, created_by, updated_by
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 0, 'ACTIVE', ?, ?)
                    """, id, orgId, req.studentId(), enrolmentCode, req.universityId(),
                    req.programmeOfferingId(), req.programmeStructureId(), req.admissionSessionId(),
                    Date.valueOf(req.admissionDate()), yearNumber, semesterId,
                    Date.valueOf(expectedCompletion), actorId, actorId);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("Student already has an active enrolment for this programme offering");
        }

        recordProgression(orgId, id, req.admissionSessionId(), null, null,
                yearNumber, semesterId, "ADMITTED", 0, "Initial enrolment", actorId);
        return get(orgId, id);
    }

    @Override
    @Transactional(readOnly = true)
    public StudentEnrolmentResponse get(UUID orgId, UUID id) {
        List<StudentEnrolmentResponse> rows = jdbc.query(
                ENROLMENT_SELECT + " WHERE se.organisation_id = ? AND se.id = ?",
                this::mapEnrolment, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Student enrolment");
        return rows.getFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public List<StudentEnrolmentResponse> listForStudent(UUID orgId, UUID studentId) {
        return jdbc.query(
                ENROLMENT_SELECT + " WHERE se.organisation_id = ? AND se.student_id = ? ORDER BY se.created_at DESC",
                this::mapEnrolment, orgId, studentId);
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StudentEnrolmentResponse> list(UUID orgId, UUID universityId, UUID programmeOfferingId,
                                                 UUID semesterId, String status,
                                                 int page, int size) {
        long offset = paginate(page, size);
        StringBuilder where = new StringBuilder(" WHERE se.organisation_id = ?");
        List<Object> params = new ArrayList<>(List.of(orgId));
        if (universityId != null) { where.append(" AND se.university_id = ?"); params.add(universityId); }
        if (programmeOfferingId != null) { where.append(" AND se.programme_offering_id = ?"); params.add(programmeOfferingId); }
        if (semesterId != null) { where.append(" AND se.current_semester_id = ?"); params.add(semesterId); }
        if (status != null) { where.append(" AND se.enrolment_status = ?"); params.add(status); }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM student_enrolments se" + where,
                Long.class, params.toArray());
        params.add(size); params.add(offset);
        List<StudentEnrolmentResponse> rows = jdbc.query(
                ENROLMENT_SELECT + where + " ORDER BY se.created_at DESC, se.id LIMIT ? OFFSET ?",
                this::mapEnrolment, params.toArray());
        return new PageImpl<>(rows, PageRequest.of(page, size), total == null ? 0 : total);
    }

    @Override
    public StudentEnrolmentResponse promote(UUID orgId, UUID id, UUID actorId, PromoteRequest req) {
        StudentEnrolmentResponse current = lock(orgId, id, req.version());
        if (!"ACTIVE".equals(current.enrolmentStatus())) {
            throw ApiException.conflict("Only active enrolments can be promoted");
        }
        var targetSem = jdbc.query("""
                SELECT academic_year_number, semester_number FROM semesters
                WHERE organisation_id = ? AND structure_id = ? AND id = ? AND status = 'ACTIVE'
                """, (rs, row) -> new int[]{rs.getInt("academic_year_number"), rs.getInt("semester_number")},
                orgId, current.programmeStructureId(), req.targetSemesterId());
        if (targetSem.isEmpty()) {
            throw ApiException.badRequest("Target semester must belong to the student's programme structure");
        }
        int targetYear = targetSem.getFirst()[0];
        int targetSemNo = targetSem.getFirst()[1];
        if (targetSemNo <= current.currentSemesterNumber()) {
            throw ApiException.badRequest("Target semester must be later than the current semester");
        }
        boolean sessionValid = Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM academic_sessions
                    WHERE organisation_id = ? AND university_id = ? AND id = ? AND status = 'ACTIVE'
                )
                """, Boolean.class, orgId, current.universityId(), req.targetSessionId()));
        if (!sessionValid) {
            throw ApiException.badRequest("Target academic session must belong to the student's university");
        }
        int backlogs = req.backlogCount() != null ? req.backlogCount() : current.backlogCount();
        jdbc.update("""
                UPDATE student_enrolments
                SET current_academic_year = ?, current_semester_id = ?, backlog_count = ?,
                    updated_by = ?, version = version + 1
                WHERE organisation_id = ? AND id = ?
                """, targetYear, req.targetSemesterId(), backlogs, actorId, orgId, id);

        recordProgression(orgId, id, req.targetSessionId(),
                current.currentAcademicYear(), current.currentSemesterId(),
                targetYear, req.targetSemesterId(), "PROMOTED", backlogs, trimOrNull(req.remarks()), actorId);
        return get(orgId, id);
    }

    @Override
    public StudentEnrolmentResponse updateBacklogs(UUID orgId, UUID id, UUID actorId, UpdateBacklogsRequest req) {
        StudentEnrolmentResponse current = lock(orgId, id, req.version());
        jdbc.update("""
                UPDATE student_enrolments SET backlog_count = ?, updated_by = ?, version = version + 1
                WHERE organisation_id = ? AND id = ?
                """, req.backlogCount(), actorId, orgId, id);
        recordProgression(orgId, id, current.admissionSessionId(),
                current.currentAcademicYear(), current.currentSemesterId(),
                current.currentAcademicYear(), current.currentSemesterId(),
                "BACKLOG_UPDATED", req.backlogCount(), trimOrNull(req.remarks()), actorId);
        return get(orgId, id);
    }

    @Override
    public StudentEnrolmentResponse changeStatus(UUID orgId, UUID id, UUID actorId, EnrolmentStatusRequest req) {
        StudentEnrolmentResponse current = lock(orgId, id, req.version());
        if (current.enrolmentStatus().equals(req.status())) return current;
        String action = switch (req.status()) {
            case "COMPLETED" -> "COMPLETED";
            case "SUSPENDED" -> "SUSPENDED";
            case "WITHDRAWN" -> "WITHDRAWN";
            case "ACTIVE" -> "REINSTATED";
            case "ON_HOLD" -> "SUSPENDED";
            default -> throw ApiException.badRequest("Invalid student enrolment status: " + req.status());
        };
        try {
            jdbc.update("""
                    UPDATE student_enrolments SET enrolment_status = ?, updated_by = ?, version = version + 1
                    WHERE organisation_id = ? AND id = ?
                    """, req.status(), actorId, orgId, id);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("Student already has another active enrolment for this programme offering");
        }
        recordProgression(orgId, id, current.admissionSessionId(),
                current.currentAcademicYear(), current.currentSemesterId(),
                current.currentAcademicYear(), current.currentSemesterId(),
                action, current.backlogCount(), trimOrNull(req.remarks()), actorId);
        return get(orgId, id);
    }

    @Override
    @Transactional(readOnly = true)
    public List<ProgressionEntryResponse> progressionHistory(UUID orgId, UUID enrolmentId) {
        get(orgId, enrolmentId);
        return jdbc.query("""
                SELECT sap.*, ses.session_code, sem.semester_name AS to_semester_name
                FROM student_academic_progression sap
                JOIN academic_sessions ses ON ses.id = sap.academic_session_id AND ses.organisation_id = sap.organisation_id
                JOIN semesters sem ON sem.id = sap.to_semester_id
                WHERE sap.organisation_id = ? AND sap.enrolment_id = ?
                ORDER BY sap.occurred_at DESC, sap.id DESC
                """, (rs, row) -> new ProgressionEntryResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("enrolment_id", UUID.class),
                rs.getObject("academic_session_id", UUID.class),
                rs.getString("session_code"),
                rs.getObject("from_academic_year", Integer.class),
                rs.getObject("from_semester_id", UUID.class),
                rs.getInt("to_academic_year"),
                rs.getObject("to_semester_id", UUID.class),
                rs.getString("to_semester_name"),
                rs.getString("action"),
                rs.getInt("backlog_count"),
                rs.getString("remarks"),
                rs.getObject("actor_id", UUID.class),
                toInstant(rs, "occurred_at")), orgId, enrolmentId);
    }

    @Override
    @Transactional(readOnly = true)
    public EligibilityResponse checkExamEligibility(UUID orgId, UUID studentId,
                                                    UUID programmeStructureId, UUID semesterId) {
        List<StudentEnrolmentResponse> rows = jdbc.query(
                ENROLMENT_SELECT + " WHERE se.organisation_id = ? AND se.student_id = ? AND se.programme_structure_id = ? ORDER BY se.created_at DESC LIMIT 1",
                this::mapEnrolment, orgId, studentId, programmeStructureId);
        if (rows.isEmpty()) {
            return new EligibilityResponse(studentId, programmeStructureId, semesterId, false,
                    "Student is not enrolled in this programme structure", null, null, 0);
        }
        StudentEnrolmentResponse enr = rows.getFirst();
        if (!"ACTIVE".equals(enr.enrolmentStatus())) {
            return new EligibilityResponse(studentId, programmeStructureId, semesterId, false,
                    "Enrolment status is " + enr.enrolmentStatus(), enr.enrolmentCode(),
                    enr.enrolmentStatus(), enr.backlogCount());
        }
        if (semesterId != null && !semesterId.equals(enr.currentSemesterId())) {
            Integer targetSemNo = jdbc.query(
                    "SELECT semester_number FROM semesters WHERE organisation_id = ? AND structure_id = ? AND id = ?",
                    (rs, row) -> rs.getInt("semester_number"), orgId, programmeStructureId, semesterId)
                    .stream().findFirst().orElse(null);
            if (targetSemNo == null) {
                return new EligibilityResponse(studentId, programmeStructureId, semesterId, false,
                        "Semester does not belong to programme structure", enr.enrolmentCode(),
                        enr.enrolmentStatus(), enr.backlogCount());
            }
            if (targetSemNo > enr.currentSemesterNumber()) {
                return new EligibilityResponse(studentId, programmeStructureId, semesterId, false,
                        "Student has not yet progressed to semester " + targetSemNo, enr.enrolmentCode(),
                        enr.enrolmentStatus(), enr.backlogCount());
            }
        }
        return new EligibilityResponse(studentId, programmeStructureId, semesterId, true,
                "Eligible", enr.enrolmentCode(), enr.enrolmentStatus(), enr.backlogCount());
    }

    private StudentEnrolmentResponse lock(UUID orgId, UUID id, long version) {
        List<StudentEnrolmentResponse> rows = jdbc.query(
                ENROLMENT_SELECT + " WHERE se.organisation_id = ? AND se.id = ? FOR UPDATE OF se",
                this::mapEnrolment, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Student enrolment");
        if (rows.getFirst().version() != version) {
            throw ApiException.conflict("Student enrolment has changed; reload and try again");
        }
        return rows.getFirst();
    }

    private void recordProgression(UUID orgId, UUID enrolmentId, UUID sessionId,
                                   Integer fromYear, UUID fromSemId, int toYear, UUID toSemId,
                                   String action, int backlogs, String remarks, UUID actorId) {
        jdbc.update("""
                INSERT INTO student_academic_progression (
                    id, organisation_id, enrolment_id, academic_session_id,
                    from_academic_year, from_semester_id, to_academic_year, to_semester_id,
                    action, backlog_count, remarks, actor_id
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """, UUID.randomUUID(), orgId, enrolmentId, sessionId,
                fromYear, fromSemId, toYear, toSemId, action, backlogs, remarks, actorId);
    }

    private StudentEnrolmentResponse mapEnrolment(ResultSet rs, int row) throws SQLException {
        return new StudentEnrolmentResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("student_id", UUID.class),
                rs.getString("enrolment_code"),
                rs.getObject("university_id", UUID.class),
                rs.getString("university_code"),
                rs.getString("university_name"),
                rs.getObject("department_id", UUID.class),
                rs.getString("department_name"),
                rs.getObject("degree_id", UUID.class),
                rs.getString("degree_code"),
                rs.getString("degree_name"),
                rs.getObject("programme_id", UUID.class),
                rs.getString("programme_code"),
                rs.getString("programme_name"),
                rs.getObject("specialisation_id", UUID.class),
                rs.getString("specialisation_name"),
                rs.getObject("programme_offering_id", UUID.class),
                rs.getObject("programme_structure_id", UUID.class),
                rs.getInt("structure_version"),
                rs.getInt("total_duration_years"),
                rs.getObject("admission_session_id", UUID.class),
                rs.getString("admission_session_code"),
                toLocalDate(rs, "admission_date"),
                rs.getInt("current_academic_year"),
                rs.getObject("current_semester_id", UUID.class),
                rs.getInt("current_semester_number"),
                rs.getString("current_semester_name"),
                rs.getString("current_phase_name"),
                toLocalDate(rs, "expected_completion_date"),
                rs.getInt("backlog_count"),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.STUDENT_ENROLMENT_STATUS, rs.getString("enrolment_status")),
                toInstant(rs, "created_at"),
                toInstant(rs, "updated_at"),
                rs.getLong("version"));
    }

    private static String trimOrNull(String s) { return (s == null || s.isBlank()) ? null : s.trim(); }
    private static long paginate(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw ApiException.badRequest("page must be >= 0 and size must be from 1 to 100");
        return (long) page * size;
    }
    private static LocalDate toLocalDate(ResultSet rs, String col) throws SQLException {
        Date d = rs.getDate(col); return d == null ? null : d.toLocalDate();
    }
    private static Instant toInstant(ResultSet rs, String col) throws SQLException {
        Timestamp ts = rs.getTimestamp(col); return ts == null ? null : ts.toInstant();
    }
}
