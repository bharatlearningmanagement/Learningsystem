package com.lms.exam.service.academic;


import com.lms.exam.config.DomainConfigurationProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.exam.application.ApiException;
import com.lms.exam.bean.request.academic.AcademicStructureRequests.CreatePhaseRequest;
import com.lms.exam.bean.request.academic.AcademicStructureRequests.CreateSessionRequest;
import com.lms.exam.bean.request.academic.AcademicStructureRequests.CreateStructureRequest;
import com.lms.exam.bean.request.academic.AcademicStructureRequests.GenerateSessionsRequest;
import com.lms.exam.bean.response.academic.AcademicStructureResponses.AcademicYearResponse;
import com.lms.exam.bean.response.academic.AcademicStructureResponses.PhaseResponse;
import com.lms.exam.bean.response.academic.AcademicStructureResponses.SemesterResponse;
import com.lms.exam.bean.response.academic.AcademicStructureResponses.SessionResponse;
import com.lms.exam.bean.response.academic.AcademicStructureResponses.StructureResponse;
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
import java.util.UUID;

@Service
@Transactional
public class AcademicStructureServiceImpl implements AcademicStructureService {
    private static final String STRUCTURE_SELECT = """
            SELECT ps.*,
                   o.university_id, u.name AS university_name,
                   o.department_id, d.name AS department_name,
                   dg.id AS degree_id, dg.name AS degree_name,
                   o.programme_id, p.name AS programme_name,
                   o.specialisation_id, sp.name AS specialisation_name
            FROM programme_structures ps
            JOIN programme_offerings o ON o.id = ps.programme_offering_id AND o.organisation_id = ps.organisation_id
            JOIN universities u ON u.id = o.university_id AND u.organisation_id = ps.organisation_id
            JOIN academic_departments d ON d.id = o.department_id AND d.organisation_id = ps.organisation_id
            JOIN programmes p ON p.id = o.programme_id AND p.organisation_id = ps.organisation_id
            JOIN degrees dg ON dg.id = p.degree_id AND dg.organisation_id = ps.organisation_id
            LEFT JOIN specialisations sp ON sp.id = o.specialisation_id AND sp.organisation_id = ps.organisation_id
            """;

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public AcademicStructureServiceImpl(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Override
    public StructureResponse createStructure(UUID orgId, UUID actorId, UUID corrId, CreateStructureRequest req) {
        boolean offeringExists = Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM programme_offerings
                    WHERE organisation_id = ? AND id = ? AND status = 'ACTIVE'
                )
                """, Boolean.class, orgId, req.programmeOfferingId()));
        if (!offeringExists) {
            throw ApiException.notFound("Active programme offering");
        }
        if (req.effectiveFrom() != null && req.effectiveTo() != null && req.effectiveTo().isBefore(req.effectiveFrom())) {
            throw ApiException.badRequest("Effective end date must not be before start date");
        }
        if (req.totalSemesters() < req.totalDurationYears()) {
            throw ApiException.badRequest("Total semesters/terms must be at least equal to total duration years");
        }

        // Lock offering row to serialize structure version numbering
        jdbc.queryForList("SELECT id FROM programme_offerings WHERE organisation_id = ? AND id = ? FOR UPDATE",
                orgId, req.programmeOfferingId());
        Integer nextVersion = jdbc.queryForObject("""
                SELECT COALESCE(MAX(structure_version), 0) + 1
                FROM programme_structures
                WHERE organisation_id = ? AND programme_offering_id = ?
                """, Integer.class, orgId, req.programmeOfferingId());

        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO programme_structures (
                    id, organisation_id, programme_offering_id, structure_version,
                    total_duration_years, total_semesters, academic_pattern,
                    effective_from, effective_to, status, created_by, updated_by
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                """, id, orgId, req.programmeOfferingId(), nextVersion == null ? 1 : nextVersion,
                req.totalDurationYears(), req.totalSemesters(), req.academicPattern(),
                toSqlDate(req.effectiveFrom()), toSqlDate(req.effectiveTo()), actorId, actorId);

        if (req.autoGenerateTerms()) {
            generateTermsInternal(orgId, id, req.totalDurationYears(), req.totalSemesters(), req.academicPattern());
        }

        StructureResponse created = getStructure(orgId, id);
        audit(orgId, "PROGRAMME_STRUCTURE", id, actorId, "CREATED", null, created, corrId);
        return created;
    }

    @Override
    @Transactional(readOnly = true)
    public StructureResponse getStructure(UUID orgId, UUID id) {
        List<StructureResponse> rows = jdbc.query(
                STRUCTURE_SELECT + " WHERE ps.organisation_id = ? AND ps.id = ?", this::mapStructure, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Programme structure");
        return rows.getFirst();
    }

    @Override
    public StructureResponse setStructureStatus(UUID orgId, UUID id, UUID actorId, UUID corrId,
                                                long version, String status) {
        StructureResponse current = lockStructure(orgId, id, version);
        if (current.status() == status) return current;
        jdbc.update("UPDATE programme_structures SET status = ?, updated_by = ?, version = version + 1 WHERE organisation_id = ? AND id = ?",
                status, actorId, orgId, id);
        StructureResponse updated = getStructure(orgId, id);
        audit(orgId, "PROGRAMME_STRUCTURE", id, actorId, status, current, updated, corrId);
        return updated;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<StructureResponse> listStructures(UUID orgId, UUID programmeOfferingId, String status,
                                                  int page, int size) {
        long offset = paginate(page, size);
        StringBuilder where = new StringBuilder(" WHERE ps.organisation_id = ?");
        List<Object> params = new ArrayList<>(List.of(orgId));
        if (programmeOfferingId != null) { where.append(" AND ps.programme_offering_id = ?"); params.add(programmeOfferingId); }
        if (status != null) { where.append(" AND ps.status = ?"); params.add(status); }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM programme_structures ps" + where, Long.class, params.toArray());
        params.add(size); params.add(offset);
        List<StructureResponse> rows = jdbc.query(
                STRUCTURE_SELECT + where + " ORDER BY ps.created_at DESC, ps.structure_version DESC LIMIT ? OFFSET ?",
                this::mapStructure, params.toArray());
        return new PageImpl<>(rows, PageRequest.of(page, size), total == null ? 0 : total);
    }

    @Override
    public PhaseResponse addPhase(UUID orgId, UUID structureId, UUID actorId, UUID corrId, CreatePhaseRequest req) {
        StructureResponse structure = getStructure(orgId, structureId);
        if (req.endYear() < req.startYear() || req.endYear() > structure.totalDurationYears()) {
            throw ApiException.badRequest("Phase year range must be within 1.." + structure.totalDurationYears());
        }
        if (req.endSemester() < req.startSemester() || req.endSemester() > structure.totalSemesters()) {
            throw ApiException.badRequest("Phase semester range must be within 1.." + structure.totalSemesters());
        }
        if (req.qualificationId() != null) {
            boolean qualExists = Boolean.TRUE.equals(jdbc.queryForObject(
                    "SELECT EXISTS (SELECT 1 FROM degrees WHERE organisation_id = ? AND id = ? AND status = 'ACTIVE')",
                    Boolean.class, orgId, req.qualificationId()));
            if (!qualExists) throw ApiException.notFound("Active qualification degree");
        }
        // Prevent overlapping semester ranges within the same structure
        Boolean overlap = jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM programme_phases
                    WHERE organisation_id = ? AND structure_id = ? AND status = 'ACTIVE'
                      AND NOT (end_semester < ? OR start_semester > ?)
                )
                """, Boolean.class, orgId, structureId, req.startSemester(), req.endSemester());
        if (Boolean.TRUE.equals(overlap)) {
            throw ApiException.conflict("Phase semester range overlaps an existing active phase in this structure");
        }

        UUID phaseId = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO programme_phases (
                        id, organisation_id, structure_id, sequence_no, phase_name, qualification_id,
                        start_year, end_year, start_semester, end_semester, exit_qualification_allowed,
                        status, created_by, updated_by
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                    """, phaseId, orgId, structureId, req.sequenceNo(), req.phaseName().trim(), req.qualificationId(),
                    req.startYear(), req.endYear(), req.startSemester(), req.endSemester(),
                    req.exitQualificationAllowed(), actorId, actorId);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("Phase sequence number already exists for this structure");
        }

        // Link any already-generated years & semesters to this phase
        jdbc.update("""
                UPDATE academic_years SET phase_id = ?
                WHERE organisation_id = ? AND structure_id = ? AND year_number BETWEEN ? AND ?
                """, phaseId, orgId, structureId, req.startYear(), req.endYear());
        jdbc.update("""
                UPDATE semesters SET phase_id = ?
                WHERE organisation_id = ? AND structure_id = ? AND semester_number BETWEEN ? AND ?
                """, phaseId, orgId, structureId, req.startSemester(), req.endSemester());

        PhaseResponse created = listPhases(orgId, structureId).stream()
                .filter(p -> p.id().equals(phaseId)).findFirst().orElseThrow();
        audit(orgId, "PROGRAMME_PHASE", phaseId, actorId, "CREATED", null, created, corrId);
        return created;
    }

    @Override
    @Transactional(readOnly = true)
    public List<PhaseResponse> listPhases(UUID orgId, UUID structureId) {
        getStructure(orgId, structureId);
        return jdbc.query("""
                SELECT pp.*, d.code AS qualification_code, d.name AS qualification_name
                FROM programme_phases pp
                LEFT JOIN degrees d ON d.id = pp.qualification_id AND d.organisation_id = pp.organisation_id
                WHERE pp.organisation_id = ? AND pp.structure_id = ?
                ORDER BY pp.sequence_no
                """, (rs, row) -> new PhaseResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("structure_id", UUID.class),
                rs.getInt("sequence_no"),
                rs.getString("phase_name"),
                rs.getObject("qualification_id", UUID.class),
                rs.getString("qualification_code"),
                rs.getString("qualification_name"),
                rs.getInt("start_year"),
                rs.getInt("end_year"),
                rs.getInt("start_semester"),
                rs.getInt("end_semester"),
                rs.getBoolean("exit_qualification_allowed"),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.ACADEMIC_STATUS, rs.getString("status")),
                rs.getLong("version")), orgId, structureId);
    }

    @Override
    public List<AcademicYearResponse> generateTerms(UUID orgId, UUID structureId, UUID actorId, UUID corrId) {
        StructureResponse structure = getStructure(orgId, structureId);
        generateTermsInternal(orgId, structureId, structure.totalDurationYears(),
                structure.totalSemesters(), structure.academicPattern());
        // Apply existing phases to newly generated years/semesters
        for (PhaseResponse phase : listPhases(orgId, structureId)) {
            if ("ACTIVE".equals(phase.status())) {
                jdbc.update("""
                        UPDATE academic_years SET phase_id = ?
                        WHERE organisation_id = ? AND structure_id = ? AND year_number BETWEEN ? AND ?
                        """, phase.id(), orgId, structureId, phase.startYear(), phase.endYear());
                jdbc.update("""
                        UPDATE semesters SET phase_id = ?
                        WHERE organisation_id = ? AND structure_id = ? AND semester_number BETWEEN ? AND ?
                        """, phase.id(), orgId, structureId, phase.startSemester(), phase.endSemester());
            }
        }
        return listYears(orgId, structureId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<AcademicYearResponse> listYears(UUID orgId, UUID structureId) {
        getStructure(orgId, structureId);
        return jdbc.query("""
                SELECT ay.*, pp.phase_name
                FROM academic_years ay
                LEFT JOIN programme_phases pp ON pp.id = ay.phase_id AND pp.organisation_id = ay.organisation_id
                WHERE ay.organisation_id = ? AND ay.structure_id = ?
                ORDER BY ay.year_number
                """, (rs, row) -> new AcademicYearResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("structure_id", UUID.class),
                rs.getInt("year_number"),
                rs.getString("year_name"),
                rs.getObject("phase_id", UUID.class),
                rs.getString("phase_name"),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.ACADEMIC_STATUS, rs.getString("status"))), orgId, structureId);
    }

    @Override
    @Transactional(readOnly = true)
    public List<SemesterResponse> listSemesters(UUID orgId, UUID structureId, Integer academicYearNumber, UUID phaseId) {
        getStructure(orgId, structureId);
        StringBuilder sql = new StringBuilder("""
                SELECT s.*, pp.phase_name
                FROM semesters s
                LEFT JOIN programme_phases pp ON pp.id = s.phase_id AND pp.organisation_id = s.organisation_id
                WHERE s.organisation_id = ? AND s.structure_id = ?
                """);
        List<Object> params = new ArrayList<>(List.of(orgId, structureId));
        if (academicYearNumber != null) { sql.append(" AND s.academic_year_number = ?"); params.add(academicYearNumber); }
        if (phaseId != null) { sql.append(" AND s.phase_id = ?"); params.add(phaseId); }
        sql.append(" ORDER BY s.semester_number");
        return jdbc.query(sql.toString(), (rs, row) -> new SemesterResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("structure_id", UUID.class),
                rs.getObject("academic_year_id", UUID.class),
                rs.getInt("academic_year_number"),
                rs.getInt("semester_number"),
                rs.getString("semester_name"),
                rs.getObject("phase_id", UUID.class),
                rs.getString("phase_name"),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.ACADEMIC_STATUS, rs.getString("status"))), params.toArray());
    }

    @Override
    public SessionResponse createSession(UUID orgId, UUID actorId, UUID corrId, CreateSessionRequest req) {
        requireActiveUniversity(orgId, req.universityId());
        if (!req.endDate().isAfter(req.startDate())) {
            throw ApiException.badRequest("Session end date must be after start date");
        }
        if (req.isCurrent()) {
            jdbc.update("""
                    UPDATE academic_sessions SET is_current = FALSE, updated_by = ?, version = version + 1
                    WHERE organisation_id = ? AND university_id = ? AND is_current = TRUE
                    """, actorId, orgId, req.universityId());
        }
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO academic_sessions (
                        id, organisation_id, university_id, session_code, session_name,
                        start_date, end_date, is_current, status, created_by, updated_by
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                    """, id, orgId, req.universityId(), req.sessionCode().trim(), req.sessionName().trim(),
                    Date.valueOf(req.startDate()), Date.valueOf(req.endDate()), req.isCurrent(), actorId, actorId);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("An academic session with this code already exists for the university");
        }
        SessionResponse created = getSession(orgId, id);
        audit(orgId, "ACADEMIC_SESSION", id, actorId, "CREATED", null, created, corrId);
        return created;
    }

    @Override
    public List<SessionResponse> generateSessions(UUID orgId, UUID actorId, UUID corrId, GenerateSessionsRequest req) {
        requireActiveUniversity(orgId, req.universityId());
        int month = req.startMonth() == null ? 7 : req.startMonth();
        int day = req.startDay() == null ? 1 : req.startDay();
        int count = req.count() == null ? 5 : req.count();
        List<SessionResponse> generated = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            int y1 = req.startYear() + i;
            int y2 = y1 + 1;
            String code = y1 + "-" + y2;
            LocalDate start = LocalDate.of(y1, month, day);
            LocalDate end = start.plusYears(1).minusDays(1);
            Boolean exists = jdbc.queryForObject("""
                    SELECT EXISTS (
                        SELECT 1 FROM academic_sessions
                        WHERE organisation_id = ? AND university_id = ? AND lower(session_code) = lower(?)
                    )
                    """, Boolean.class, orgId, req.universityId(), code);
            if (Boolean.TRUE.equals(exists)) {
                continue;
            }
            UUID id = UUID.randomUUID();
            jdbc.update("""
                    INSERT INTO academic_sessions (
                        id, organisation_id, university_id, session_code, session_name,
                        start_date, end_date, is_current, status, created_by, updated_by
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, FALSE, 'ACTIVE', ?, ?)
                    """, id, orgId, req.universityId(), code, "Academic Session " + code,
                    Date.valueOf(start), Date.valueOf(end), actorId, actorId);
            SessionResponse created = getSession(orgId, id);
            audit(orgId, "ACADEMIC_SESSION", id, actorId, "GENERATED", null, created, corrId);
            generated.add(created);
        }
        return generated;
    }

    @Override
    public SessionResponse setCurrentSession(UUID orgId, UUID sessionId, UUID actorId, UUID corrId, long version) {
        SessionResponse current = lockSession(orgId, sessionId, version);
        if (!"ACTIVE".equals(current.status())) {
            throw ApiException.conflict("Only an active session can be set as current");
        }
        if (current.isCurrent()) return current;
        jdbc.update("""
                UPDATE academic_sessions SET is_current = FALSE, updated_by = ?, version = version + 1
                WHERE organisation_id = ? AND university_id = ? AND is_current = TRUE AND id <> ?
                """, actorId, orgId, current.universityId(), sessionId);
        jdbc.update("""
                UPDATE academic_sessions SET is_current = TRUE, updated_by = ?, version = version + 1
                WHERE organisation_id = ? AND id = ?
                """, actorId, orgId, sessionId);
        SessionResponse updated = getSession(orgId, sessionId);
        audit(orgId, "ACADEMIC_SESSION", sessionId, actorId, "SET_CURRENT", current, updated, corrId);
        return updated;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<SessionResponse> listSessions(UUID orgId, UUID universityId, String status, int page, int size) {
        long offset = paginate(page, size);
        StringBuilder where = new StringBuilder(" WHERE s.organisation_id = ?");
        List<Object> params = new ArrayList<>(List.of(orgId));
        if (universityId != null) { where.append(" AND s.university_id = ?"); params.add(universityId); }
        if (status != null) { where.append(" AND s.status = ?"); params.add(status); }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM academic_sessions s" + where, Long.class, params.toArray());
        params.add(size); params.add(offset);
        List<SessionResponse> rows = jdbc.query("""
                SELECT s.*, u.name AS university_name FROM academic_sessions s
                JOIN universities u ON u.id = s.university_id AND u.organisation_id = s.organisation_id
                """ + where + " ORDER BY s.start_date ASC, s.id LIMIT ? OFFSET ?", this::mapSession, params.toArray());
        return new PageImpl<>(rows, PageRequest.of(page, size), total == null ? 0 : total);
    }

    private void generateTermsInternal(UUID orgId, UUID structureId, int totalYears, int totalSemesters, String pattern) {
        List<UUID> yearIds = new ArrayList<>();
        for (int year = 1; year <= totalYears; year++) {
            UUID existingYearId = jdbc.query("""
                    SELECT id FROM academic_years WHERE organisation_id = ? AND structure_id = ? AND year_number = ?
                    """, (rs, row) -> rs.getObject("id", UUID.class), orgId, structureId, year)
                    .stream().findFirst().orElse(null);
            if (existingYearId == null) {
                existingYearId = UUID.randomUUID();
                jdbc.update("""
                        INSERT INTO academic_years (id, organisation_id, structure_id, year_number, year_name, status)
                        VALUES (?, ?, ?, ?, ?, 'ACTIVE')
                        """, existingYearId, orgId, structureId, year, "Year " + year);
            }
            yearIds.add(existingYearId);
        }

        String termLabel = switch (pattern) {
            case "ANNUAL" -> "Year";
            case "TRIMESTER" -> "Trimester";
            case "SEMESTER", "CUSTOM" -> "Semester";
            default -> "Semester";
        };
        int basePerYear = totalSemesters / totalYears;
        int remainder = totalSemesters % totalYears;
        int semNumber = 1;
        for (int year = 1; year <= totalYears; year++) {
            int countForYear = basePerYear + (year <= remainder ? 1 : 0);
            UUID yearId = yearIds.get(year - 1);
            for (int k = 0; k < countForYear && semNumber <= totalSemesters; k++, semNumber++) {
                Boolean exists = jdbc.queryForObject("""
                        SELECT EXISTS (
                            SELECT 1 FROM semesters WHERE organisation_id = ? AND structure_id = ? AND semester_number = ?
                        )
                        """, Boolean.class, orgId, structureId, semNumber);
                if (!Boolean.TRUE.equals(exists)) {
                    jdbc.update("""
                            INSERT INTO semesters (
                                id, organisation_id, structure_id, academic_year_id,
                                academic_year_number, semester_number, semester_name, status
                            ) VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE')
                            """, UUID.randomUUID(), orgId, structureId, yearId,
                            year, semNumber, termLabel + " " + semNumber);
                }
            }
        }
    }

    private StructureResponse lockStructure(UUID orgId, UUID id, long version) {
        List<StructureResponse> rows = jdbc.query(
                STRUCTURE_SELECT + " WHERE ps.organisation_id = ? AND ps.id = ? FOR UPDATE OF ps",
                this::mapStructure, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Programme structure");
        if (rows.getFirst().version() != version) throw ApiException.conflict("Programme structure has changed; reload and try again");
        return rows.getFirst();
    }

    private SessionResponse getSession(UUID orgId, UUID id) {
        List<SessionResponse> rows = jdbc.query("""
                SELECT s.*, u.name AS university_name FROM academic_sessions s
                JOIN universities u ON u.id = s.university_id AND u.organisation_id = s.organisation_id
                WHERE s.organisation_id = ? AND s.id = ?
                """, this::mapSession, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Academic session");
        return rows.getFirst();
    }

    private SessionResponse lockSession(UUID orgId, UUID id, long version) {
        List<SessionResponse> rows = jdbc.query("""
                SELECT s.*, u.name AS university_name FROM academic_sessions s
                JOIN universities u ON u.id = s.university_id AND u.organisation_id = s.organisation_id
                WHERE s.organisation_id = ? AND s.id = ? FOR UPDATE OF s
                """, this::mapSession, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Academic session");
        if (rows.getFirst().version() != version) throw ApiException.conflict("Academic session has changed; reload and try again");
        return rows.getFirst();
    }

    private void requireActiveUniversity(UUID orgId, UUID universityId) {
        boolean exists = Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM universities WHERE organisation_id = ? AND id = ? AND status = 'ACTIVE')",
                Boolean.class, orgId, universityId));
        if (!exists) throw ApiException.notFound("Active university");
    }

    private void audit(UUID orgId, String entityType, UUID entityId, UUID actorId, String action,
                       Object oldVal, Object newVal, UUID corrId) {
        jdbc.update("""
                INSERT INTO academic_master_audit_logs (
                    id, organisation_id, entity_type, entity_id, actor_id, action,
                    old_values, new_values, correlation_id
                ) VALUES (?, ?, ?, ?, ?, ?, CAST(? AS jsonb), CAST(? AS jsonb), ?)
                """, UUID.randomUUID(), orgId, entityType, entityId, actorId, action,
                toJson(oldVal), toJson(newVal), corrId);
    }

    private String toJson(Object value) {
        if (value == null) return null;
        try {
            return objectMapper.writeValueAsString(objectMapper.valueToTree(value));
        } catch (JsonProcessingException | IllegalArgumentException ex) {
            throw new IllegalStateException("Failed to serialize audit payload", ex);
        }
    }

    private StructureResponse mapStructure(ResultSet rs, int row) throws SQLException {
        return new StructureResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("programme_offering_id", UUID.class),
                rs.getObject("university_id", UUID.class), rs.getString("university_name"),
                rs.getObject("department_id", UUID.class), rs.getString("department_name"),
                rs.getObject("degree_id", UUID.class), rs.getString("degree_name"),
                rs.getObject("programme_id", UUID.class), rs.getString("programme_name"),
                rs.getObject("specialisation_id", UUID.class), rs.getString("specialisation_name"),
                rs.getInt("structure_version"), rs.getInt("total_duration_years"), rs.getInt("total_semesters"),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.ACADEMIC_PATTERN, rs.getString("academic_pattern")),
                toLocalDate(rs, "effective_from"), toLocalDate(rs, "effective_to"),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.ACADEMIC_STATUS, rs.getString("status")),
                toInstant(rs, "created_at"), toInstant(rs, "updated_at"), rs.getLong("version"));
    }

    private SessionResponse mapSession(ResultSet rs, int row) throws SQLException {
        return new SessionResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("university_id", UUID.class), rs.getString("university_name"),
                rs.getString("session_code"), rs.getString("session_name"),
                toLocalDate(rs, "start_date"), toLocalDate(rs, "end_date"),
                rs.getBoolean("is_current"), DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.ACADEMIC_STATUS, rs.getString("status")),
                toInstant(rs, "created_at"), toInstant(rs, "updated_at"), rs.getLong("version"));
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
