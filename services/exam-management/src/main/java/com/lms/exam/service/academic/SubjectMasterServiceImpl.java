package com.lms.exam.service.academic;


import com.lms.exam.config.DomainConfigurationProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.exam.application.ApiException;
import com.lms.exam.bean.request.academic.SubjectRequests.CreateMappingRequest;
import com.lms.exam.bean.request.academic.SubjectRequests.CreateSubjectRequest;
import com.lms.exam.bean.request.academic.SubjectRequests.UpdateMappingRequest;
import com.lms.exam.bean.request.academic.SubjectRequests.UpdateSubjectRequest;
import com.lms.exam.bean.response.academic.SubjectResponses.MappingResponse;
import com.lms.exam.bean.response.academic.SubjectResponses.SubjectResponse;
import org.springframework.dao.DuplicateKeyException;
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
public class SubjectMasterServiceImpl implements SubjectMasterService {
    private static final String MAPPING_SELECT = """
            SELECT m.*,
                   ps.structure_version,
                   o.programme_id, p.name AS programme_name,
                   sem.academic_year_number, sem.semester_number, sem.semester_name, sem.phase_id,
                   pp.phase_name,
                   sub.subject_code, sub.subject_name, sub.subject_type
            FROM programme_subject_mappings m
            JOIN programme_structures ps ON ps.id = m.programme_structure_id AND ps.organisation_id = m.organisation_id
            JOIN programme_offerings o ON o.id = ps.programme_offering_id AND o.organisation_id = m.organisation_id
            JOIN programmes p ON p.id = o.programme_id AND p.organisation_id = m.organisation_id
            JOIN semesters sem ON sem.id = m.semester_id AND sem.structure_id = m.programme_structure_id
            LEFT JOIN programme_phases pp ON pp.id = sem.phase_id AND pp.organisation_id = m.organisation_id
            JOIN subjects sub ON sub.id = m.subject_id AND sub.organisation_id = m.organisation_id
            """;

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public SubjectMasterServiceImpl(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    @Override
    public SubjectResponse createSubject(UUID orgId, UUID actorId, UUID corrId, CreateSubjectRequest req) {
        requireActiveEntity("universities", orgId, req.universityId(), "University");
        String code = normalizeCode(req.subjectCode(), "Subject code");
        String name = requireTrimmed(req.subjectName(), "Subject name", 200);
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO subjects (id, organisation_id, university_id, subject_code, subject_name,
                        description, subject_type, default_credits, status, created_by, updated_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                    """, id, orgId, req.universityId(), code, name, trimOrNull(req.description()),
                    req.subjectType(), req.defaultCredits(), actorId, actorId);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("A subject with this code already exists in the selected university");
        }
        SubjectResponse created = getSubject(orgId, id);
        audit(orgId, "SUBJECT", id, actorId, "CREATED", null, created, corrId);
        return created;
    }

    @Override
    public SubjectResponse updateSubject(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateSubjectRequest req) {
        SubjectResponse current = lockSubject(orgId, id, req.version());
        String code = normalizeCode(req.subjectCode(), "Subject code");
        String name = requireTrimmed(req.subjectName(), "Subject name", 200);
        try {
            jdbc.update("""
                    UPDATE subjects SET subject_code = ?, subject_name = ?, description = ?,
                        subject_type = ?, default_credits = ?, updated_by = ?, version = version + 1
                    WHERE organisation_id = ? AND id = ?
                    """, code, name, trimOrNull(req.description()), req.subjectType(),
                    req.defaultCredits(), actorId, orgId, id);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("A subject with this code already exists in the selected university");
        }
        SubjectResponse updated = getSubject(orgId, id);
        audit(orgId, "SUBJECT", id, actorId, "UPDATED", current, updated, corrId);
        return updated;
    }

    @Override
    public SubjectResponse setSubjectStatus(UUID orgId, UUID id, UUID actorId, UUID corrId,
                                            long version, String status) {
        SubjectResponse current = lockSubject(orgId, id, version);
        if (current.status() == status) return current;
        jdbc.update("UPDATE subjects SET status = ?, updated_by = ?, version = version + 1 WHERE organisation_id = ? AND id = ?",
                status, actorId, orgId, id);
        SubjectResponse updated = getSubject(orgId, id);
        audit(orgId, "SUBJECT", id, actorId, status, current, updated, corrId);
        return updated;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<SubjectResponse> listSubjects(UUID orgId, UUID universityId, String subjectType,
                                              String status, String q, int page, int size) {
        long offset = paginate(page, size);
        StringBuilder where = new StringBuilder(" WHERE s.organisation_id = ?");
        List<Object> params = new ArrayList<>(List.of(orgId));
        if (universityId != null) { where.append(" AND s.university_id = ?"); params.add(universityId); }
        if (subjectType != null) { where.append(" AND s.subject_type = ?"); params.add(subjectType); }
        if (status != null) { where.append(" AND s.status = ?"); params.add(status); }
        String trimmed = trimOrNull(q);
        if (trimmed != null) {
            String pat = "%" + trimmed.toLowerCase(Locale.ROOT) + "%";
            where.append(" AND (lower(s.subject_code) LIKE ? OR lower(s.subject_name) LIKE ?)");
            params.add(pat); params.add(pat);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM subjects s" + where, Long.class, params.toArray());
        params.add(size); params.add(offset);
        List<SubjectResponse> rows = jdbc.query("""
                SELECT s.*, u.name AS university_name FROM subjects s
                JOIN universities u ON u.id = s.university_id AND u.organisation_id = s.organisation_id
                """ + where + " ORDER BY lower(s.subject_name), s.id LIMIT ? OFFSET ?",
                this::mapSubject, params.toArray());
        return new PageImpl<>(rows, PageRequest.of(page, size), total == null ? 0 : total);
    }

    @Override
    public MappingResponse createMapping(UUID orgId, UUID actorId, UUID corrId, CreateMappingRequest req) {
        validateDateRange(req.effectiveFrom(), req.effectiveTo());
        requireActiveEntity("programme_structures", orgId, req.programmeStructureId(), "Programme structure");
        boolean semMatches = Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM semesters
                    WHERE organisation_id = ? AND structure_id = ? AND id = ? AND status = 'ACTIVE'
                )
                """, Boolean.class, orgId, req.programmeStructureId(), req.semesterId()));
        if (!semMatches) {
            throw ApiException.badRequest("Active semester must belong to the selected programme structure");
        }
        List<BigDecimal> defaultCredits = jdbc.query("""
                SELECT default_credits FROM subjects WHERE organisation_id = ? AND id = ? AND status = 'ACTIVE'
                """, (rs, row) -> rs.getBigDecimal("default_credits"), orgId, req.subjectId());
        if (defaultCredits.isEmpty()) {
            throw ApiException.notFound("Active subject");
        }
        BigDecimal credits = req.credits() != null ? req.credits() : defaultCredits.getFirst();
        String codeOverride = trimOrNull(req.subjectCodeOverride());
        if (codeOverride != null) codeOverride = normalizeCode(codeOverride, "Subject code override");

        Integer nextMappingVersion = jdbc.queryForObject("""
                SELECT COALESCE(MAX(mapping_version), 0) + 1
                FROM programme_subject_mappings
                WHERE organisation_id = ? AND programme_structure_id = ? AND semester_id = ? AND subject_id = ?
                """, Integer.class, orgId, req.programmeStructureId(), req.semesterId(), req.subjectId());

        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO programme_subject_mappings (
                        id, organisation_id, programme_structure_id, semester_id, subject_id,
                        subject_code_override, credits, is_mandatory, mapping_version,
                        effective_from, effective_to, status, created_by, updated_by
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                    """, id, orgId, req.programmeStructureId(), req.semesterId(), req.subjectId(),
                    codeOverride, credits, req.isMandatory(), nextMappingVersion == null ? 1 : nextMappingVersion,
                    toSqlDate(req.effectiveFrom()), toSqlDate(req.effectiveTo()), actorId, actorId);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("This subject is already actively mapped to the selected structure and semester");
        }
        MappingResponse created = getMapping(orgId, id);
        audit(orgId, "PROGRAMME_SUBJECT_MAPPING", id, actorId, "CREATED", null, created, corrId);
        return created;
    }

    @Override
    public MappingResponse updateMapping(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateMappingRequest req) {
        validateDateRange(req.effectiveFrom(), req.effectiveTo());
        MappingResponse current = lockMapping(orgId, id, req.version());
        String codeOverride = trimOrNull(req.subjectCodeOverride());
        if (codeOverride != null) codeOverride = normalizeCode(codeOverride, "Subject code override");
        jdbc.update("""
                UPDATE programme_subject_mappings SET
                    subject_code_override = ?, credits = ?, is_mandatory = ?,
                    effective_from = ?, effective_to = ?, updated_by = ?, version = version + 1
                WHERE organisation_id = ? AND id = ?
                """, codeOverride, req.credits(), req.isMandatory(),
                toSqlDate(req.effectiveFrom()), toSqlDate(req.effectiveTo()), actorId, orgId, id);
        MappingResponse updated = getMapping(orgId, id);
        audit(orgId, "PROGRAMME_SUBJECT_MAPPING", id, actorId, "UPDATED", current, updated, corrId);
        return updated;
    }

    @Override
    public MappingResponse setMappingStatus(UUID orgId, UUID id, UUID actorId, UUID corrId,
                                            long version, String status) {
        MappingResponse current = lockMapping(orgId, id, version);
        if (current.status() == status) return current;
        try {
            jdbc.update("""
                    UPDATE programme_subject_mappings SET status = ?, updated_by = ?, version = version + 1
                    WHERE organisation_id = ? AND id = ?
                    """, status, actorId, orgId, id);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("Another active mapping already exists for this subject and semester");
        }
        MappingResponse updated = getMapping(orgId, id);
        audit(orgId, "PROGRAMME_SUBJECT_MAPPING", id, actorId, status, current, updated, corrId);
        return updated;
    }

    @Override
    @Transactional(readOnly = true)
    public MappingResponse getMapping(UUID orgId, UUID id) {
        List<MappingResponse> rows = jdbc.query(
                MAPPING_SELECT + " WHERE m.organisation_id = ? AND m.id = ?", this::mapMapping, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Programme subject mapping");
        return rows.getFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<MappingResponse> listMappings(UUID orgId, UUID programmeStructureId, UUID semesterId, UUID phaseId,
                                              UUID subjectId, Boolean isMandatory, String status,
                                              int page, int size) {
        long offset = paginate(page, size);
        StringBuilder where = new StringBuilder(" WHERE m.organisation_id = ?");
        List<Object> params = new ArrayList<>(List.of(orgId));
        if (programmeStructureId != null) { where.append(" AND m.programme_structure_id = ?"); params.add(programmeStructureId); }
        if (semesterId != null) { where.append(" AND m.semester_id = ?"); params.add(semesterId); }
        if (phaseId != null) { where.append(" AND sem.phase_id = ?"); params.add(phaseId); }
        if (subjectId != null) { where.append(" AND m.subject_id = ?"); params.add(subjectId); }
        if (isMandatory != null) { where.append(" AND m.is_mandatory = ?"); params.add(isMandatory); }
        if (status != null) { where.append(" AND m.status = ?"); params.add(status); }
        Long total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM programme_subject_mappings m
                JOIN semesters sem ON sem.id = m.semester_id AND sem.structure_id = m.programme_structure_id
                """ + where, Long.class, params.toArray());
        params.add(size); params.add(offset);
        List<MappingResponse> rows = jdbc.query(
                MAPPING_SELECT + where + " ORDER BY sem.semester_number, lower(sub.subject_name), m.id LIMIT ? OFFSET ?",
                this::mapMapping, params.toArray());
        return new PageImpl<>(rows, PageRequest.of(page, size), total == null ? 0 : total);
    }

    private SubjectResponse getSubject(UUID orgId, UUID id) {
        var rows = jdbc.query("""
                SELECT s.*, u.name AS university_name FROM subjects s
                JOIN universities u ON u.id = s.university_id AND u.organisation_id = s.organisation_id
                WHERE s.organisation_id = ? AND s.id = ?
                """, this::mapSubject, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Subject");
        return rows.getFirst();
    }

    private SubjectResponse lockSubject(UUID orgId, UUID id, long version) {
        var rows = jdbc.query("""
                SELECT s.*, u.name AS university_name FROM subjects s
                JOIN universities u ON u.id = s.university_id AND u.organisation_id = s.organisation_id
                WHERE s.organisation_id = ? AND s.id = ? FOR UPDATE OF s
                """, this::mapSubject, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Subject");
        if (rows.getFirst().version() != version) throw ApiException.conflict("Subject has changed; reload and try again");
        return rows.getFirst();
    }

    private MappingResponse lockMapping(UUID orgId, UUID id, long version) {
        var rows = jdbc.query(MAPPING_SELECT + " WHERE m.organisation_id = ? AND m.id = ? FOR UPDATE OF m",
                this::mapMapping, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Programme subject mapping");
        if (rows.getFirst().version() != version) throw ApiException.conflict("Mapping has changed; reload and try again");
        return rows.getFirst();
    }

    private void requireActiveEntity(String table, UUID orgId, UUID id, String label) {
        boolean exists = Boolean.TRUE.equals(jdbc.queryForObject(
                "SELECT EXISTS (SELECT 1 FROM " + table + " WHERE organisation_id = ? AND id = ? AND status = 'ACTIVE')",
                Boolean.class, orgId, id));
        if (!exists) throw ApiException.notFound("Active " + label);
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

    private SubjectResponse mapSubject(ResultSet rs, int row) throws SQLException {
        return new SubjectResponse(
                rs.getObject("id", UUID.class), rs.getObject("university_id", UUID.class),
                rs.getString("university_name"), rs.getString("subject_code"), rs.getString("subject_name"),
                rs.getString("description"), DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.SUBJECT_TYPE, rs.getString("subject_type")),
                rs.getBigDecimal("default_credits"), DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.ACADEMIC_STATUS, rs.getString("status")),
                toInstant(rs, "created_at"), toInstant(rs, "updated_at"), rs.getLong("version"));
    }

    private MappingResponse mapMapping(ResultSet rs, int row) throws SQLException {
        String code = rs.getString("subject_code");
        String override = rs.getString("subject_code_override");
        return new MappingResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("programme_structure_id", UUID.class), rs.getInt("structure_version"),
                rs.getObject("programme_id", UUID.class), rs.getString("programme_name"),
                rs.getObject("semester_id", UUID.class), rs.getInt("academic_year_number"),
                rs.getInt("semester_number"), rs.getString("semester_name"),
                rs.getObject("phase_id", UUID.class), rs.getString("phase_name"),
                rs.getObject("subject_id", UUID.class), code, override,
                override != null ? override : code,
                rs.getString("subject_name"), DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.SUBJECT_TYPE, rs.getString("subject_type")),
                rs.getBigDecimal("credits"), rs.getBoolean("is_mandatory"), rs.getInt("mapping_version"),
                toLocalDate(rs, "effective_from"), toLocalDate(rs, "effective_to"),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.ACADEMIC_STATUS, rs.getString("status")),
                toInstant(rs, "created_at"), toInstant(rs, "updated_at"), rs.getLong("version"));
    }

    private static void validateDateRange(LocalDate from, LocalDate to) {
        if (from != null && to != null && to.isBefore(from)) {
            throw ApiException.badRequest("Effective end date must not be before start date");
        }
    }

    private static String normalizeCode(String code, String label) {
        String trimmed = requireTrimmed(code, label, 50);
        if (!trimmed.matches("^[A-Za-z0-9][A-Za-z0-9_.-]*$")) {
            throw ApiException.badRequest(label + " must start with a letter or digit and contain only letters, digits, '-', '_' or '.'");
        }
        return trimmed.toUpperCase(Locale.ROOT);
    }

    private static String requireTrimmed(String value, String label, int max) {
        if (value == null || value.isBlank()) throw ApiException.badRequest(label + " is required");
        String trimmed = value.trim();
        if (trimmed.length() > max) throw ApiException.badRequest(label + " must not exceed " + max + " characters");
        return trimmed;
    }

    private static String trimOrNull(String value) {
        return (value == null || value.isBlank()) ? null : value.trim();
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
