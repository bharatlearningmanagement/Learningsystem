package com.lms.exam.service.academic;

import com.lms.exam.application.ApiException;
import com.lms.exam.bean.request.academic.AssessmentSchemeRequests.CreateSchemeRequest;
import com.lms.exam.bean.request.academic.AssessmentSchemeRequests.LinkExamAcademicRequest;
import com.lms.exam.bean.response.academic.AssessmentSchemeResponses.ExamAcademicLinkResponse;
import com.lms.exam.bean.response.academic.AssessmentSchemeResponses.SchemeResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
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
public class AssessmentSchemeServiceImpl implements AssessmentSchemeService {
    private static final String SCHEME_SELECT = """
            SELECT a.*,
                   COALESCE(m.subject_code_override, sub.subject_code) AS effective_subject_code,
                   sub.subject_name
            FROM assessment_schemes a
            JOIN programme_subject_mappings m ON m.id = a.programme_subject_mapping_id AND m.organisation_id = a.organisation_id
            JOIN subjects sub ON sub.id = m.subject_id AND sub.organisation_id = a.organisation_id
            """;

    private final JdbcTemplate jdbc;

    public AssessmentSchemeServiceImpl(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public SchemeResponse create(UUID orgId, UUID actorId, CreateSchemeRequest req) {
        BigDecimal sum = req.theoryMarks()
                .add(req.practicalMarks())
                .add(req.internalMarks())
                .add(req.externalMarks());
        if (sum.compareTo(req.maximumMarks()) != 0) {
            throw ApiException.badRequest(
                    "Total component marks (theory + practical + internal + external = " + sum
                            + ") must equal maximum marks (" + req.maximumMarks() + ")");
        }
        if (req.passingMarks().compareTo(req.maximumMarks()) > 0) {
            throw ApiException.badRequest("Passing marks cannot exceed maximum marks");
        }
        if (req.effectiveFrom() != null && req.effectiveTo() != null && req.effectiveTo().isBefore(req.effectiveFrom())) {
            throw ApiException.badRequest("Effective end date must not be before start date");
        }

        boolean mappingValid = Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM programme_subject_mappings
                    WHERE organisation_id = ? AND programme_structure_id = ? AND id = ? AND status = 'ACTIVE'
                )
                """, Boolean.class, orgId, req.programmeStructureId(), req.programmeSubjectMappingId()));
        if (!mappingValid) {
            throw ApiException.badRequest("Active programme-subject mapping must belong to the selected structure");
        }

        jdbc.queryForList("SELECT id FROM programme_subject_mappings WHERE organisation_id = ? AND id = ? FOR UPDATE",
                orgId, req.programmeSubjectMappingId());
        Integer nextVersion = jdbc.queryForObject("""
                SELECT COALESCE(MAX(scheme_version), 0) + 1
                FROM assessment_schemes
                WHERE organisation_id = ? AND programme_subject_mapping_id = ?
                """, Integer.class, orgId, req.programmeSubjectMappingId());

        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO assessment_schemes (
                    id, organisation_id, programme_structure_id, programme_subject_mapping_id,
                    scheme_version, maximum_marks, passing_marks, theory_marks, practical_marks,
                    internal_marks, external_marks, effective_from, effective_to, status,
                    created_by, updated_by
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'DRAFT', ?, ?)
                """, id, orgId, req.programmeStructureId(), req.programmeSubjectMappingId(),
                nextVersion == null ? 1 : nextVersion,
                req.maximumMarks(), req.passingMarks(), req.theoryMarks(), req.practicalMarks(),
                req.internalMarks(), req.externalMarks(),
                toSqlDate(req.effectiveFrom()), toSqlDate(req.effectiveTo()), actorId, actorId);
        return get(orgId, id);
    }

    @Override
    public SchemeResponse approve(UUID orgId, UUID schemeId, UUID actorId, long version) {
        return approve(orgId, schemeId, actorId, version, null);
    }

    @Override
    public SchemeResponse approve(UUID orgId, UUID schemeId, UUID actorId, long version, String remarks) {
        List<SchemeResponse> rows = jdbc.query(
                SCHEME_SELECT + " WHERE a.organisation_id = ? AND a.id = ? FOR UPDATE OF a",
                this::mapScheme, orgId, schemeId);
        if (rows.isEmpty()) throw ApiException.notFound("Assessment scheme");
        SchemeResponse current = rows.getFirst();
        if (current.version() != version) {
            throw ApiException.conflict("Assessment scheme has changed; reload and try again");
        }
        if (!"DRAFT".equals(current.status())) {
            throw ApiException.conflict("Only draft assessment schemes can be approved");
        }
        // Retire previous approved scheme for the same mapping (preserving history)
        jdbc.update("""
                UPDATE assessment_schemes SET status = 'RETIRED', updated_by = ?, version = version + 1
                WHERE organisation_id = ? AND programme_subject_mapping_id = ? AND status = 'APPROVED'
                """, actorId, orgId, current.programmeSubjectMappingId());
        String comment = (remarks == null || remarks.isBlank()) ? null : remarks.trim();
        jdbc.update("""
                UPDATE assessment_schemes SET status = 'APPROVED', approved_by = ?, approved_at = CURRENT_TIMESTAMP,
                    approval_comment = ?, updated_by = ?, version = version + 1
                WHERE organisation_id = ? AND id = ?
                """, actorId, comment, actorId, orgId, schemeId);
        return get(orgId, schemeId);
    }

    @Override
    @Transactional(readOnly = true)
    public SchemeResponse get(UUID orgId, UUID schemeId) {
        List<SchemeResponse> rows = jdbc.query(
                SCHEME_SELECT + " WHERE a.organisation_id = ? AND a.id = ?", this::mapScheme, orgId, schemeId);
        if (rows.isEmpty()) throw ApiException.notFound("Assessment scheme");
        return rows.getFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<SchemeResponse> list(UUID orgId, UUID programmeStructureId, UUID programmeSubjectMappingId,
                                     String status, int page, int size) {
        long offset = paginate(page, size);
        StringBuilder where = new StringBuilder(" WHERE a.organisation_id = ?");
        List<Object> params = new ArrayList<>(List.of(orgId));
        if (programmeStructureId != null) { where.append(" AND a.programme_structure_id = ?"); params.add(programmeStructureId); }
        if (programmeSubjectMappingId != null) { where.append(" AND a.programme_subject_mapping_id = ?"); params.add(programmeSubjectMappingId); }
        if (status != null && !status.isBlank()) { where.append(" AND a.status = ?"); params.add(status.trim().toUpperCase(Locale.ROOT)); }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM assessment_schemes a" + where, Long.class, params.toArray());
        params.add(size); params.add(offset);
        List<SchemeResponse> rows = jdbc.query(
                SCHEME_SELECT + where + " ORDER BY a.created_at DESC, a.scheme_version DESC LIMIT ? OFFSET ?",
                this::mapScheme, params.toArray());
        return new PageImpl<>(rows, PageRequest.of(page, size), total == null ? 0 : total);
    }

    @Override
    public ExamAcademicLinkResponse linkExam(UUID orgId, UUID examId, UUID actorId, LinkExamAcademicRequest req) {
        List<String> statuses = jdbc.query("""
                SELECT status FROM examinations WHERE organisation_id = ? AND id = ? AND deleted_at IS NULL FOR UPDATE
                """, (rs, row) -> rs.getString("status"), orgId, examId);
        if (statuses.isEmpty()) throw ApiException.notFound("Examination");
        if (!List.of("DRAFT", "READY_FOR_REVIEW", "APPROVED").contains(statuses.getFirst())) {
            throw ApiException.conflict("Cannot alter academic master links after examination publication");
        }
        // Validate coherent hierarchy: offering -> structure -> semester -> mapping
        Boolean hierarchyOk = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM programme_subject_mappings m
                    JOIN semesters sem ON sem.id = m.semester_id AND sem.structure_id = m.programme_structure_id
                    JOIN programme_structures ps ON ps.id = m.programme_structure_id AND ps.organisation_id = m.organisation_id
                    JOIN programme_offerings o ON o.id = ps.programme_offering_id AND o.organisation_id = m.organisation_id
                    WHERE m.organisation_id = ?
                      AND o.university_id = ?
                      AND o.department_id = ?
                      AND o.id = ?
                      AND ps.id = ?
                      AND sem.id = ?
                      AND m.id = ?
                )
                """, Boolean.class, orgId, req.universityId(), req.departmentId(),
                req.programmeOfferingId(), req.programmeStructureId(), req.semesterId(),
                req.programmeSubjectMappingId());
        if (!Boolean.TRUE.equals(hierarchyOk)) {
            throw ApiException.badRequest("Academic hierarchy (university -> department -> offering -> structure -> semester -> subject mapping) is inconsistent");
        }
        BigDecimal maxMarks = req.maximumMarks();
        if (req.assessmentSchemeId() != null) {
            SchemeResponse scheme = get(orgId, req.assessmentSchemeId());
            if (!scheme.programmeSubjectMappingId().equals(req.programmeSubjectMappingId())) {
                throw ApiException.badRequest("Assessment scheme does not belong to the selected subject mapping");
            }
            if (maxMarks == null) maxMarks = scheme.maximumMarks();
        }
        jdbc.update("""
                UPDATE examinations SET
                    university_id = ?, department_id = ?, academic_session_id = ?,
                    programme_offering_id = ?, programme_structure_id = ?, semester_id = ?,
                    programme_subject_mapping_id = ?, assessment_scheme_id = ?,
                    paper_type = ?, maximum_marks = ?, updated_at = CURRENT_TIMESTAMP
                WHERE organisation_id = ? AND id = ?
                """, req.universityId(), req.departmentId(), req.academicSessionId(),
                req.programmeOfferingId(), req.programmeStructureId(), req.semesterId(),
                req.programmeSubjectMappingId(), req.assessmentSchemeId(),
                req.paperType() == null || req.paperType().isBlank() ? null : req.paperType().trim(),
                maxMarks, orgId, examId);
        return getExamLink(orgId, examId);
    }

    @Override
    @Transactional(readOnly = true)
    public ExamAcademicLinkResponse getExamLink(UUID orgId, UUID examId) {
        List<ExamAcademicLinkResponse> rows = jdbc.query("""
                SELECT id, exam_code, university_id, department_id, academic_session_id,
                       programme_offering_id, programme_structure_id, semester_id,
                       programme_subject_mapping_id, assessment_scheme_id, paper_type, maximum_marks
                FROM examinations WHERE organisation_id = ? AND id = ? AND deleted_at IS NULL
                """, (rs, row) -> new ExamAcademicLinkResponse(
                rs.getObject("id", UUID.class),
                rs.getString("exam_code"),
                rs.getObject("university_id", UUID.class),
                rs.getObject("department_id", UUID.class),
                rs.getObject("academic_session_id", UUID.class),
                rs.getObject("programme_offering_id", UUID.class),
                rs.getObject("programme_structure_id", UUID.class),
                rs.getObject("semester_id", UUID.class),
                rs.getObject("programme_subject_mapping_id", UUID.class),
                rs.getObject("assessment_scheme_id", UUID.class),
                rs.getString("paper_type"),
                rs.getBigDecimal("maximum_marks")), orgId, examId);
        if (rows.isEmpty()) throw ApiException.notFound("Examination");
        return rows.getFirst();
    }

    @Override
    public String generateExamCode(UUID orgId, UUID academicSessionId, UUID programmeSubjectMappingId) {
        var sessionRows = jdbc.query(
                "SELECT session_code FROM academic_sessions WHERE organisation_id = ? AND id = ?",
                (rs, row) -> rs.getString("session_code"), orgId, academicSessionId);
        if (sessionRows.isEmpty()) throw ApiException.notFound("Academic session");
        String sessionYear = sessionRows.getFirst().replaceAll("[^0-9]", "");
        if (sessionYear.length() >= 4) sessionYear = sessionYear.substring(0, 4);

        var meta = jdbc.query("""
                SELECT dg.code AS degree_code,
                       COALESCE(m.subject_code_override, sub.subject_code) AS subject_code,
                       sem.semester_number
                FROM programme_subject_mappings m
                JOIN semesters sem ON sem.id = m.semester_id AND sem.structure_id = m.programme_structure_id
                JOIN programme_structures ps ON ps.id = m.programme_structure_id AND ps.organisation_id = m.organisation_id
                JOIN programme_offerings o ON o.id = ps.programme_offering_id AND o.organisation_id = m.organisation_id
                JOIN programmes p ON p.id = o.programme_id AND p.organisation_id = m.organisation_id
                JOIN degrees dg ON dg.id = p.degree_id AND dg.organisation_id = m.organisation_id
                JOIN subjects sub ON sub.id = m.subject_id AND sub.organisation_id = m.organisation_id
                WHERE m.organisation_id = ? AND m.id = ?
                """, (rs, row) -> new String[]{
                rs.getString("degree_code"), rs.getString("subject_code"),
                String.valueOf(rs.getInt("semester_number"))}, orgId, programmeSubjectMappingId);
        if (meta.isEmpty()) throw ApiException.notFound("Programme subject mapping");

        String deg = sanitizeToken(meta.getFirst()[0], 8);
        String sub = sanitizeToken(meta.getFirst()[1], 10);
        int semNo = Integer.parseInt(meta.getFirst()[2]);
        Long seq = jdbc.queryForObject("SELECT nextval('examination_code_seq')", Long.class);
        return "EXAM-" + sessionYear + "-" + deg + "-" + sub
                + "-SEM" + String.format(Locale.ROOT, "%02d", semNo)
                + "-" + String.format(Locale.ROOT, "%03d", seq == null ? 1 : seq);
    }

    private SchemeResponse mapScheme(ResultSet rs, int row) throws SQLException {
        return new SchemeResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("programme_structure_id", UUID.class),
                rs.getObject("programme_subject_mapping_id", UUID.class),
                rs.getString("effective_subject_code"),
                rs.getString("subject_name"),
                rs.getInt("scheme_version"),
                rs.getBigDecimal("maximum_marks"),
                rs.getBigDecimal("passing_marks"),
                rs.getBigDecimal("theory_marks"),
                rs.getBigDecimal("practical_marks"),
                rs.getBigDecimal("internal_marks"),
                rs.getBigDecimal("external_marks"),
                toLocalDate(rs, "effective_from"),
                toLocalDate(rs, "effective_to"),
                rs.getString("status"),
                rs.getObject("created_by", UUID.class),
                rs.getObject("approved_by", UUID.class),
                rs.getString("approval_comment"),
                toInstant(rs, "approved_at"),
                toInstant(rs, "created_at"),
                toInstant(rs, "updated_at"),
                rs.getLong("version"));
    }

    private static String sanitizeToken(String s, int maxLen) {
        String cleaned = s.replaceAll("[^A-Za-z0-9]", "").toUpperCase(Locale.ROOT);
        return cleaned.length() > maxLen ? cleaned.substring(0, maxLen) : cleaned;
    }

    private static long paginate(int page, int size) {
        if (page < 0 || size < 1 || size > 100) throw ApiException.badRequest("page must be >= 0 and size must be from 1 to 100");
        return (long) page * size;
    }
    private static Date toSqlDate(LocalDate d) { return d == null ? null : Date.valueOf(d); }
    private static LocalDate toLocalDate(ResultSet rs, String col) throws SQLException {
        Date d = rs.getDate(col); return d == null ? null : d.toLocalDate();
    }
    private static Instant toInstant(ResultSet rs, String col) throws SQLException {
        Timestamp ts = rs.getTimestamp(col); return ts == null ? null : ts.toInstant();
    }
}
