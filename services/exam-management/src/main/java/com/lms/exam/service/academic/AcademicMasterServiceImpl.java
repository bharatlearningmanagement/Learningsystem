package com.lms.exam.service.academic;


import com.lms.exam.config.DomainConfigurationProperties;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.lms.exam.application.ApiException;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateDegreeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateDepartmentRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateOfferingRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateProgrammeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateProgrammeTypeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.CreateSpecialisationRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.UpdateDegreeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.UpdateDepartmentRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.UpdateOfferingRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.UpdateProgrammeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.UpdateProgrammeTypeRequest;
import com.lms.exam.bean.request.academic.AcademicMasterRequests.UpdateSpecialisationRequest;
import com.lms.exam.bean.response.academic.AcademicMasterResponses.DegreeResponse;
import com.lms.exam.bean.response.academic.AcademicMasterResponses.DepartmentResponse;
import com.lms.exam.bean.response.academic.AcademicMasterResponses.OfferingResponse;
import com.lms.exam.bean.response.academic.AcademicMasterResponses.ProgrammeResponse;
import com.lms.exam.bean.response.academic.AcademicMasterResponses.ProgrammeTypeResponse;
import com.lms.exam.bean.response.academic.AcademicMasterResponses.SpecialisationResponse;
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
public class AcademicMasterServiceImpl implements AcademicMasterService {
    private static final String OFFERING_SELECT = """
            SELECT o.*,
                   u.code AS university_code, u.name AS university_name,
                   d.code AS department_code, d.name AS department_name,
                   dg.id AS degree_id, dg.code AS degree_code, dg.name AS degree_name,
                   p.code AS programme_code, p.name AS programme_name,
                   pt.id AS programme_type_id, pt.name AS programme_type_name, pt.is_integrated AS is_integrated,
                   s.code AS specialisation_code, s.name AS specialisation_name
            FROM programme_offerings o
            JOIN universities u ON u.id = o.university_id AND u.organisation_id = o.organisation_id
            JOIN academic_departments d ON d.id = o.department_id AND d.organisation_id = o.organisation_id
            JOIN programmes p ON p.id = o.programme_id AND p.organisation_id = o.organisation_id
            JOIN degrees dg ON dg.id = p.degree_id AND dg.organisation_id = o.organisation_id
            JOIN programme_types pt ON pt.id = p.programme_type_id AND pt.organisation_id = o.organisation_id
            LEFT JOIN specialisations s ON s.id = o.specialisation_id AND s.organisation_id = o.organisation_id
            """;

    private static final String PROGRAMME_SELECT = """
            SELECT p.*,
                   dg.code AS degree_code, dg.name AS degree_name, dg.degree_level AS degree_level,
                   pt.code AS programme_type_code, pt.name AS programme_type_name, pt.is_integrated AS is_integrated
            FROM programmes p
            JOIN degrees dg ON dg.id = p.degree_id AND dg.organisation_id = p.organisation_id
            JOIN programme_types pt ON pt.id = p.programme_type_id AND pt.organisation_id = p.organisation_id
            """;

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public AcademicMasterServiceImpl(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    // ---------------------------------------------------------------- Departments
    @Override
    public DepartmentResponse createDepartment(UUID orgId, UUID actorId, UUID corrId, CreateDepartmentRequest req) {
        requireActiveUniversity(orgId, req.universityId());
        String code = normalizeCode(req.code(), "Department code");
        String name = requireTrimmed(req.name(), "Department name", 200);
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO academic_departments (id, organisation_id, university_id, code, name, description,
                        external_department_id, status, created_by, updated_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                    """, id, orgId, req.universityId(), code, name, trimOrNull(req.description()),
                    req.externalDepartmentId(), actorId, actorId);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("A department with this code already exists in the selected university");
        }
        DepartmentResponse created = getDepartment(orgId, id);
        audit(orgId, "DEPARTMENT", id, actorId, "CREATED", null, created, corrId);
        return created;
    }

    @Override
    public DepartmentResponse updateDepartment(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateDepartmentRequest req) {
        DepartmentResponse current = lockDepartment(orgId, id, req.version());
        String code = normalizeCode(req.code(), "Department code");
        String name = requireTrimmed(req.name(), "Department name", 200);
        try {
            jdbc.update("""
                    UPDATE academic_departments SET code = ?, name = ?, description = ?,
                        external_department_id = ?, updated_by = ?, version = version + 1
                    WHERE organisation_id = ? AND id = ?
                    """, code, name, trimOrNull(req.description()), req.externalDepartmentId(), actorId, orgId, id);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("A department with this code already exists in the selected university");
        }
        DepartmentResponse updated = getDepartment(orgId, id);
        audit(orgId, "DEPARTMENT", id, actorId, "UPDATED", current, updated, corrId);
        return updated;
    }

    @Override
    public DepartmentResponse setDepartmentStatus(UUID orgId, UUID id, UUID actorId, UUID corrId,
                                                  long version, String status) {
        DepartmentResponse current = lockDepartment(orgId, id, version);
        if (current.status() == status) return current;
        jdbc.update("UPDATE academic_departments SET status = ?, updated_by = ?, version = version + 1 WHERE organisation_id = ? AND id = ?",
                status, actorId, orgId, id);
        DepartmentResponse updated = getDepartment(orgId, id);
        audit(orgId, "DEPARTMENT", id, actorId, status, current, updated, corrId);
        return updated;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<DepartmentResponse> listDepartments(UUID orgId, UUID universityId, String status,
                                                      String q, int page, int size) {
        long offset = paginate(page, size);
        StringBuilder where = new StringBuilder(" WHERE d.organisation_id = ?");
        List<Object> params = new ArrayList<>(List.of(orgId));
        if (universityId != null) { where.append(" AND d.university_id = ?"); params.add(universityId); }
        if (status != null) { where.append(" AND d.status = ?"); params.add(status); }
        appendSearch(where, params, q, "d.code", "d.name");
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM academic_departments d" + where, Long.class, params.toArray());
        params.add(size); params.add(offset);
        List<DepartmentResponse> rows = jdbc.query("""
                SELECT d.*, u.name AS university_name FROM academic_departments d
                JOIN universities u ON u.id = d.university_id AND u.organisation_id = d.organisation_id
                """ + where + " ORDER BY lower(d.name), d.id LIMIT ? OFFSET ?", this::mapDepartment, params.toArray());
        return new PageImpl<>(rows, PageRequest.of(page, size), total == null ? 0 : total);
    }

    // ---------------------------------------------------------------- Programme Types
    @Override
    public ProgrammeTypeResponse createProgrammeType(UUID orgId, UUID actorId, UUID corrId, CreateProgrammeTypeRequest req) {
        String code = normalizeCode(req.code(), "Programme type code");
        String name = requireTrimmed(req.name(), "Programme type name", 150);
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO programme_types (id, organisation_id, code, name, description, is_integrated,
                        status, created_by, updated_by)
                    VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                    """, id, orgId, code, name, trimOrNull(req.description()), req.isIntegrated(), actorId, actorId);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("A programme type with this code already exists");
        }
        ProgrammeTypeResponse created = getProgrammeType(orgId, id);
        audit(orgId, "PROGRAMME_TYPE", id, actorId, "CREATED", null, created, corrId);
        return created;
    }

    @Override
    public ProgrammeTypeResponse updateProgrammeType(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateProgrammeTypeRequest req) {
        ProgrammeTypeResponse current = lockProgrammeType(orgId, id, req.version());
        String code = normalizeCode(req.code(), "Programme type code");
        String name = requireTrimmed(req.name(), "Programme type name", 150);
        try {
            jdbc.update("""
                    UPDATE programme_types SET code = ?, name = ?, description = ?, is_integrated = ?,
                        updated_by = ?, version = version + 1
                    WHERE organisation_id = ? AND id = ?
                    """, code, name, trimOrNull(req.description()), req.isIntegrated(), actorId, orgId, id);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("A programme type with this code already exists");
        }
        ProgrammeTypeResponse updated = getProgrammeType(orgId, id);
        audit(orgId, "PROGRAMME_TYPE", id, actorId, "UPDATED", current, updated, corrId);
        return updated;
    }

    @Override
    public ProgrammeTypeResponse setProgrammeTypeStatus(UUID orgId, UUID id, UUID actorId, UUID corrId,
                                                        long version, String status) {
        ProgrammeTypeResponse current = lockProgrammeType(orgId, id, version);
        if (current.status() == status) return current;
        jdbc.update("UPDATE programme_types SET status = ?, updated_by = ?, version = version + 1 WHERE organisation_id = ? AND id = ?",
                status, actorId, orgId, id);
        ProgrammeTypeResponse updated = getProgrammeType(orgId, id);
        audit(orgId, "PROGRAMME_TYPE", id, actorId, status, current, updated, corrId);
        return updated;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProgrammeTypeResponse> listProgrammeTypes(UUID orgId, String status, String q, int page, int size) {
        long offset = paginate(page, size);
        StringBuilder where = new StringBuilder(" WHERE organisation_id = ?");
        List<Object> params = new ArrayList<>(List.of(orgId));
        if (status != null) { where.append(" AND status = ?"); params.add(status); }
        appendSearch(where, params, q, "code", "name");
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM programme_types" + where, Long.class, params.toArray());
        params.add(size); params.add(offset);
        List<ProgrammeTypeResponse> rows = jdbc.query(
                "SELECT * FROM programme_types" + where + " ORDER BY lower(name), id LIMIT ? OFFSET ?",
                this::mapProgrammeType, params.toArray());
        return new PageImpl<>(rows, PageRequest.of(page, size), total == null ? 0 : total);
    }

    // ---------------------------------------------------------------- Degrees
    @Override
    public DegreeResponse createDegree(UUID orgId, UUID actorId, UUID corrId, CreateDegreeRequest req) {
        String code = normalizeCode(req.code(), "Degree code");
        String name = requireTrimmed(req.name(), "Degree name", 200);
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO degrees (id, organisation_id, code, name, degree_level, description,
                        status, created_by, updated_by)
                    VALUES (?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                    """, id, orgId, code, name, req.degreeLevel(), trimOrNull(req.description()), actorId, actorId);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("A degree with this code already exists");
        }
        DegreeResponse created = getDegree(orgId, id);
        audit(orgId, "DEGREE", id, actorId, "CREATED", null, created, corrId);
        return created;
    }

    @Override
    public DegreeResponse updateDegree(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateDegreeRequest req) {
        DegreeResponse current = lockDegree(orgId, id, req.version());
        String code = normalizeCode(req.code(), "Degree code");
        String name = requireTrimmed(req.name(), "Degree name", 200);
        try {
            jdbc.update("""
                    UPDATE degrees SET code = ?, name = ?, degree_level = ?, description = ?,
                        updated_by = ?, version = version + 1
                    WHERE organisation_id = ? AND id = ?
                    """, code, name, req.degreeLevel(), trimOrNull(req.description()), actorId, orgId, id);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("A degree with this code already exists");
        }
        DegreeResponse updated = getDegree(orgId, id);
        audit(orgId, "DEGREE", id, actorId, "UPDATED", current, updated, corrId);
        return updated;
    }

    @Override
    public DegreeResponse setDegreeStatus(UUID orgId, UUID id, UUID actorId, UUID corrId,
                                          long version, String status) {
        DegreeResponse current = lockDegree(orgId, id, version);
        if (current.status() == status) return current;
        jdbc.update("UPDATE degrees SET status = ?, updated_by = ?, version = version + 1 WHERE organisation_id = ? AND id = ?",
                status, actorId, orgId, id);
        DegreeResponse updated = getDegree(orgId, id);
        audit(orgId, "DEGREE", id, actorId, status, current, updated, corrId);
        return updated;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<DegreeResponse> listDegrees(UUID orgId, String level, String status, String q, int page, int size) {
        long offset = paginate(page, size);
        StringBuilder where = new StringBuilder(" WHERE organisation_id = ?");
        List<Object> params = new ArrayList<>(List.of(orgId));
        if (level != null) { where.append(" AND degree_level = ?"); params.add(level); }
        if (status != null) { where.append(" AND status = ?"); params.add(status); }
        appendSearch(where, params, q, "code", "name");
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM degrees" + where, Long.class, params.toArray());
        params.add(size); params.add(offset);
        List<DegreeResponse> rows = jdbc.query(
                "SELECT * FROM degrees" + where + " ORDER BY lower(name), id LIMIT ? OFFSET ?",
                this::mapDegree, params.toArray());
        return new PageImpl<>(rows, PageRequest.of(page, size), total == null ? 0 : total);
    }

    // ---------------------------------------------------------------- Programmes
    @Override
    public ProgrammeResponse createProgramme(UUID orgId, UUID actorId, UUID corrId, CreateProgrammeRequest req) {
        requireActiveEntity("degrees", orgId, req.degreeId(), "Degree");
        requireActiveEntity("programme_types", orgId, req.programmeTypeId(), "Programme type");
        String code = normalizeCode(req.code(), "Programme code");
        String name = requireTrimmed(req.name(), "Programme name", 200);
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO programmes (id, organisation_id, degree_id, programme_type_id, code, name,
                        description, status, created_by, updated_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                    """, id, orgId, req.degreeId(), req.programmeTypeId(), code, name,
                    trimOrNull(req.description()), actorId, actorId);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("A programme with this code already exists");
        }
        ProgrammeResponse created = getProgramme(orgId, id);
        audit(orgId, "PROGRAMME", id, actorId, "CREATED", null, created, corrId);
        return created;
    }

    @Override
    public ProgrammeResponse updateProgramme(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateProgrammeRequest req) {
        ProgrammeResponse current = lockProgramme(orgId, id, req.version());
        requireActiveEntity("degrees", orgId, req.degreeId(), "Degree");
        requireActiveEntity("programme_types", orgId, req.programmeTypeId(), "Programme type");
        String code = normalizeCode(req.code(), "Programme code");
        String name = requireTrimmed(req.name(), "Programme name", 200);
        try {
            jdbc.update("""
                    UPDATE programmes SET degree_id = ?, programme_type_id = ?, code = ?, name = ?,
                        description = ?, updated_by = ?, version = version + 1
                    WHERE organisation_id = ? AND id = ?
                    """, req.degreeId(), req.programmeTypeId(), code, name,
                    trimOrNull(req.description()), actorId, orgId, id);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("A programme with this code already exists");
        }
        ProgrammeResponse updated = getProgramme(orgId, id);
        audit(orgId, "PROGRAMME", id, actorId, "UPDATED", current, updated, corrId);
        return updated;
    }

    @Override
    public ProgrammeResponse setProgrammeStatus(UUID orgId, UUID id, UUID actorId, UUID corrId,
                                                long version, String status) {
        ProgrammeResponse current = lockProgramme(orgId, id, version);
        if (current.status() == status) return current;
        jdbc.update("UPDATE programmes SET status = ?, updated_by = ?, version = version + 1 WHERE organisation_id = ? AND id = ?",
                status, actorId, orgId, id);
        ProgrammeResponse updated = getProgramme(orgId, id);
        audit(orgId, "PROGRAMME", id, actorId, status, current, updated, corrId);
        return updated;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<ProgrammeResponse> listProgrammes(UUID orgId, UUID degreeId, UUID programmeTypeId,
                                                    String status, String q, int page, int size) {
        long offset = paginate(page, size);
        StringBuilder where = new StringBuilder(" WHERE p.organisation_id = ?");
        List<Object> params = new ArrayList<>(List.of(orgId));
        if (degreeId != null) { where.append(" AND p.degree_id = ?"); params.add(degreeId); }
        if (programmeTypeId != null) { where.append(" AND p.programme_type_id = ?"); params.add(programmeTypeId); }
        if (status != null) { where.append(" AND p.status = ?"); params.add(status); }
        appendSearch(where, params, q, "p.code", "p.name");
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM programmes p" + where, Long.class, params.toArray());
        params.add(size); params.add(offset);
        List<ProgrammeResponse> rows = jdbc.query(
                PROGRAMME_SELECT + where + " ORDER BY lower(p.name), p.id LIMIT ? OFFSET ?",
                this::mapProgramme, params.toArray());
        return new PageImpl<>(rows, PageRequest.of(page, size), total == null ? 0 : total);
    }

    // ---------------------------------------------------------------- Specialisations
    @Override
    public SpecialisationResponse createSpecialisation(UUID orgId, UUID actorId, UUID corrId, CreateSpecialisationRequest req) {
        String code = normalizeCode(req.code(), "Specialisation code");
        String name = requireTrimmed(req.name(), "Specialisation name", 200);
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO specialisations (id, organisation_id, code, name, description,
                        status, created_by, updated_by)
                    VALUES (?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                    """, id, orgId, code, name, trimOrNull(req.description()), actorId, actorId);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("A specialisation with this code already exists");
        }
        SpecialisationResponse created = getSpecialisation(orgId, id);
        audit(orgId, "SPECIALISATION", id, actorId, "CREATED", null, created, corrId);
        return created;
    }

    @Override
    public SpecialisationResponse updateSpecialisation(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateSpecialisationRequest req) {
        SpecialisationResponse current = lockSpecialisation(orgId, id, req.version());
        String code = normalizeCode(req.code(), "Specialisation code");
        String name = requireTrimmed(req.name(), "Specialisation name", 200);
        try {
            jdbc.update("""
                    UPDATE specialisations SET code = ?, name = ?, description = ?,
                        updated_by = ?, version = version + 1
                    WHERE organisation_id = ? AND id = ?
                    """, code, name, trimOrNull(req.description()), actorId, orgId, id);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("A specialisation with this code already exists");
        }
        SpecialisationResponse updated = getSpecialisation(orgId, id);
        audit(orgId, "SPECIALISATION", id, actorId, "UPDATED", current, updated, corrId);
        return updated;
    }

    @Override
    public SpecialisationResponse setSpecialisationStatus(UUID orgId, UUID id, UUID actorId, UUID corrId,
                                                          long version, String status) {
        SpecialisationResponse current = lockSpecialisation(orgId, id, version);
        if (current.status() == status) return current;
        jdbc.update("UPDATE specialisations SET status = ?, updated_by = ?, version = version + 1 WHERE organisation_id = ? AND id = ?",
                status, actorId, orgId, id);
        SpecialisationResponse updated = getSpecialisation(orgId, id);
        audit(orgId, "SPECIALISATION", id, actorId, status, current, updated, corrId);
        return updated;
    }

    @Override
    @Transactional(readOnly = true)
    public Page<SpecialisationResponse> listSpecialisations(UUID orgId, String status, String q, int page, int size) {
        long offset = paginate(page, size);
        StringBuilder where = new StringBuilder(" WHERE organisation_id = ?");
        List<Object> params = new ArrayList<>(List.of(orgId));
        if (status != null) { where.append(" AND status = ?"); params.add(status); }
        appendSearch(where, params, q, "code", "name");
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM specialisations" + where, Long.class, params.toArray());
        params.add(size); params.add(offset);
        List<SpecialisationResponse> rows = jdbc.query(
                "SELECT * FROM specialisations" + where + " ORDER BY lower(name), id LIMIT ? OFFSET ?",
                this::mapSpecialisation, params.toArray());
        return new PageImpl<>(rows, PageRequest.of(page, size), total == null ? 0 : total);
    }

    // ---------------------------------------------------------------- Programme Offerings
    @Override
    public OfferingResponse createOffering(UUID orgId, UUID actorId, UUID corrId, CreateOfferingRequest req) {
        validateDateRange(req.effectiveFrom(), req.effectiveTo());
        requireActiveUniversity(orgId, req.universityId());
        boolean deptMatches = Boolean.TRUE.equals(jdbc.queryForObject("""
                SELECT EXISTS (
                    SELECT 1 FROM academic_departments
                    WHERE organisation_id = ? AND university_id = ? AND id = ? AND status = 'ACTIVE'
                )
                """, Boolean.class, orgId, req.universityId(), req.departmentId()));
        if (!deptMatches) {
            throw ApiException.badRequest("Active department must belong to the selected university");
        }
        requireActiveEntity("programmes", orgId, req.programmeId(), "Programme");
        if (req.specialisationId() != null) {
            requireActiveEntity("specialisations", orgId, req.specialisationId(), "Specialisation");
        }
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO programme_offerings (id, organisation_id, university_id, department_id,
                        programme_id, specialisation_id, effective_from, effective_to, status, created_by, updated_by)
                    VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                    """, id, orgId, req.universityId(), req.departmentId(), req.programmeId(), req.specialisationId(),
                    toSqlDate(req.effectiveFrom()), toSqlDate(req.effectiveTo()), actorId, actorId);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict(
                    "An active programme offering already exists for this university, department, programme, and specialisation");
        }
        OfferingResponse created = getOffering(orgId, id);
        audit(orgId, "PROGRAMME_OFFERING", id, actorId, "CREATED", null, created, corrId);
        return created;
    }

    @Override
    public OfferingResponse updateOffering(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateOfferingRequest req) {
        validateDateRange(req.effectiveFrom(), req.effectiveTo());
        OfferingResponse current = lockOffering(orgId, id, req.version());
        jdbc.update("""
                UPDATE programme_offerings SET effective_from = ?, effective_to = ?,
                    updated_by = ?, version = version + 1
                WHERE organisation_id = ? AND id = ?
                """, toSqlDate(req.effectiveFrom()), toSqlDate(req.effectiveTo()), actorId, orgId, id);
        OfferingResponse updated = getOffering(orgId, id);
        audit(orgId, "PROGRAMME_OFFERING", id, actorId, "UPDATED", current, updated, corrId);
        return updated;
    }

    @Override
    public OfferingResponse setOfferingStatus(UUID orgId, UUID id, UUID actorId, UUID corrId,
                                              long version, String status) {
        OfferingResponse current = lockOffering(orgId, id, version);
        if (current.status() == status) return current;
        try {
            jdbc.update("UPDATE programme_offerings SET status = ?, updated_by = ?, version = version + 1 WHERE organisation_id = ? AND id = ?",
                    status, actorId, orgId, id);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("Another active offering already exists for this combination");
        }
        OfferingResponse updated = getOffering(orgId, id);
        audit(orgId, "PROGRAMME_OFFERING", id, actorId, status, current, updated, corrId);
        return updated;
    }

    @Override
    @Transactional(readOnly = true)
    public OfferingResponse getOffering(UUID orgId, UUID id) {
        List<OfferingResponse> rows = jdbc.query(
                OFFERING_SELECT + " WHERE o.organisation_id = ? AND o.id = ?", this::mapOffering, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Programme offering");
        return rows.getFirst();
    }

    @Override
    @Transactional(readOnly = true)
    public Page<OfferingResponse> listOfferings(UUID orgId, UUID universityId, UUID departmentId, UUID degreeId,
                                                UUID programmeId, UUID specialisationId, String status,
                                                int page, int size) {
        long offset = paginate(page, size);
        StringBuilder where = new StringBuilder(" WHERE o.organisation_id = ?");
        List<Object> params = new ArrayList<>(List.of(orgId));
        if (universityId != null) { where.append(" AND o.university_id = ?"); params.add(universityId); }
        if (departmentId != null) { where.append(" AND o.department_id = ?"); params.add(departmentId); }
        if (degreeId != null) { where.append(" AND dg.id = ?"); params.add(degreeId); }
        if (programmeId != null) { where.append(" AND o.programme_id = ?"); params.add(programmeId); }
        if (specialisationId != null) { where.append(" AND o.specialisation_id = ?"); params.add(specialisationId); }
        if (status != null) { where.append(" AND o.status = ?"); params.add(status); }
        Long total = jdbc.queryForObject("""
                SELECT COUNT(*) FROM programme_offerings o
                JOIN programmes p ON p.id = o.programme_id AND p.organisation_id = o.organisation_id
                JOIN degrees dg ON dg.id = p.degree_id AND dg.organisation_id = o.organisation_id
                """ + where, Long.class, params.toArray());
        params.add(size); params.add(offset);
        List<OfferingResponse> rows = jdbc.query(
                OFFERING_SELECT + where + " ORDER BY lower(u.name), lower(d.name), lower(p.name), o.id LIMIT ? OFFSET ?",
                this::mapOffering, params.toArray());
        return new PageImpl<>(rows, PageRequest.of(page, size), total == null ? 0 : total);
    }

    // ---------------------------------------------------------------- Helpers
    private DepartmentResponse getDepartment(UUID orgId, UUID id) {
        var rows = jdbc.query("""
                SELECT d.*, u.name AS university_name FROM academic_departments d
                JOIN universities u ON u.id = d.university_id AND u.organisation_id = d.organisation_id
                WHERE d.organisation_id = ? AND d.id = ?
                """, this::mapDepartment, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Department");
        return rows.getFirst();
    }

    private DepartmentResponse lockDepartment(UUID orgId, UUID id, long version) {
        var rows = jdbc.query("""
                SELECT d.*, u.name AS university_name FROM academic_departments d
                JOIN universities u ON u.id = d.university_id AND u.organisation_id = d.organisation_id
                WHERE d.organisation_id = ? AND d.id = ? FOR UPDATE OF d
                """, this::mapDepartment, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Department");
        if (rows.getFirst().version() != version) throw ApiException.conflict("Department has changed; reload and try again");
        return rows.getFirst();
    }

    private ProgrammeTypeResponse getProgrammeType(UUID orgId, UUID id) {
        var rows = jdbc.query("SELECT * FROM programme_types WHERE organisation_id = ? AND id = ?",
                this::mapProgrammeType, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Programme type");
        return rows.getFirst();
    }

    private ProgrammeTypeResponse lockProgrammeType(UUID orgId, UUID id, long version) {
        var rows = jdbc.query("SELECT * FROM programme_types WHERE organisation_id = ? AND id = ? FOR UPDATE",
                this::mapProgrammeType, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Programme type");
        if (rows.getFirst().version() != version) throw ApiException.conflict("Programme type has changed; reload and try again");
        return rows.getFirst();
    }

    private DegreeResponse getDegree(UUID orgId, UUID id) {
        var rows = jdbc.query("SELECT * FROM degrees WHERE organisation_id = ? AND id = ?",
                this::mapDegree, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Degree");
        return rows.getFirst();
    }

    private DegreeResponse lockDegree(UUID orgId, UUID id, long version) {
        var rows = jdbc.query("SELECT * FROM degrees WHERE organisation_id = ? AND id = ? FOR UPDATE",
                this::mapDegree, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Degree");
        if (rows.getFirst().version() != version) throw ApiException.conflict("Degree has changed; reload and try again");
        return rows.getFirst();
    }

    private ProgrammeResponse getProgramme(UUID orgId, UUID id) {
        var rows = jdbc.query(PROGRAMME_SELECT + " WHERE p.organisation_id = ? AND p.id = ?",
                this::mapProgramme, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Programme");
        return rows.getFirst();
    }

    private ProgrammeResponse lockProgramme(UUID orgId, UUID id, long version) {
        var rows = jdbc.query(PROGRAMME_SELECT + " WHERE p.organisation_id = ? AND p.id = ? FOR UPDATE OF p",
                this::mapProgramme, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Programme");
        if (rows.getFirst().version() != version) throw ApiException.conflict("Programme has changed; reload and try again");
        return rows.getFirst();
    }

    private SpecialisationResponse getSpecialisation(UUID orgId, UUID id) {
        var rows = jdbc.query("SELECT * FROM specialisations WHERE organisation_id = ? AND id = ?",
                this::mapSpecialisation, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Specialisation");
        return rows.getFirst();
    }

    private SpecialisationResponse lockSpecialisation(UUID orgId, UUID id, long version) {
        var rows = jdbc.query("SELECT * FROM specialisations WHERE organisation_id = ? AND id = ? FOR UPDATE",
                this::mapSpecialisation, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Specialisation");
        if (rows.getFirst().version() != version) throw ApiException.conflict("Specialisation has changed; reload and try again");
        return rows.getFirst();
    }

    private OfferingResponse lockOffering(UUID orgId, UUID id, long version) {
        var rows = jdbc.query(OFFERING_SELECT + " WHERE o.organisation_id = ? AND o.id = ? FOR UPDATE OF o",
                this::mapOffering, orgId, id);
        if (rows.isEmpty()) throw ApiException.notFound("Programme offering");
        if (rows.getFirst().version() != version) throw ApiException.conflict("Programme offering has changed; reload and try again");
        return rows.getFirst();
    }

    private void requireActiveUniversity(UUID orgId, UUID universityId) {
        requireActiveEntity("universities", orgId, universityId, "University");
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
                toJsonObject(oldVal), toJsonObject(newVal), corrId);
    }

    private String toJsonObject(Object value) {
        if (value == null) return null;
        try {
            ObjectNode node = objectMapper.valueToTree(value);
            return objectMapper.writeValueAsString(node);
        } catch (JsonProcessingException | IllegalArgumentException ex) {
            throw new IllegalStateException("Failed to serialize academic audit payload", ex);
        }
    }

    private DepartmentResponse mapDepartment(ResultSet rs, int row) throws SQLException {
        return new DepartmentResponse(
                rs.getObject("id", UUID.class), rs.getObject("university_id", UUID.class),
                rs.getString("university_name"), rs.getString("code"), rs.getString("name"),
                rs.getString("description"), rs.getObject("external_department_id", UUID.class),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.ACADEMIC_STATUS, rs.getString("status")),
                toInstant(rs, "created_at"), toInstant(rs, "updated_at"), rs.getLong("version"));
    }

    private ProgrammeTypeResponse mapProgrammeType(ResultSet rs, int row) throws SQLException {
        return new ProgrammeTypeResponse(
                rs.getObject("id", UUID.class), rs.getString("code"), rs.getString("name"),
                rs.getString("description"), rs.getBoolean("is_integrated"),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.ACADEMIC_STATUS, rs.getString("status")),
                toInstant(rs, "created_at"), toInstant(rs, "updated_at"), rs.getLong("version"));
    }

    private DegreeResponse mapDegree(ResultSet rs, int row) throws SQLException {
        return new DegreeResponse(
                rs.getObject("id", UUID.class), rs.getString("code"), rs.getString("name"),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.DEGREE_LEVEL, rs.getString("degree_level")), rs.getString("description"),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.ACADEMIC_STATUS, rs.getString("status")),
                toInstant(rs, "created_at"), toInstant(rs, "updated_at"), rs.getLong("version"));
    }

    private ProgrammeResponse mapProgramme(ResultSet rs, int row) throws SQLException {
        return new ProgrammeResponse(
                rs.getObject("id", UUID.class), rs.getObject("degree_id", UUID.class),
                rs.getString("degree_code"), rs.getString("degree_name"),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.DEGREE_LEVEL, rs.getString("degree_level")),
                rs.getObject("programme_type_id", UUID.class), rs.getString("programme_type_code"),
                rs.getString("programme_type_name"), rs.getBoolean("is_integrated"),
                rs.getString("code"), rs.getString("name"), rs.getString("description"),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.ACADEMIC_STATUS, rs.getString("status")),
                toInstant(rs, "created_at"), toInstant(rs, "updated_at"), rs.getLong("version"));
    }

    private SpecialisationResponse mapSpecialisation(ResultSet rs, int row) throws SQLException {
        return new SpecialisationResponse(
                rs.getObject("id", UUID.class), rs.getString("code"), rs.getString("name"),
                rs.getString("description"), DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.ACADEMIC_STATUS, rs.getString("status")),
                toInstant(rs, "created_at"), toInstant(rs, "updated_at"), rs.getLong("version"));
    }

    private OfferingResponse mapOffering(ResultSet rs, int row) throws SQLException {
        return new OfferingResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("university_id", UUID.class), rs.getString("university_code"), rs.getString("university_name"),
                rs.getObject("department_id", UUID.class), rs.getString("department_code"), rs.getString("department_name"),
                rs.getObject("degree_id", UUID.class), rs.getString("degree_code"), rs.getString("degree_name"),
                rs.getObject("programme_id", UUID.class), rs.getString("programme_code"), rs.getString("programme_name"),
                rs.getObject("programme_type_id", UUID.class), rs.getString("programme_type_name"), rs.getBoolean("is_integrated"),
                rs.getObject("specialisation_id", UUID.class), rs.getString("specialisation_code"), rs.getString("specialisation_name"),
                toLocalDate(rs, "effective_from"), toLocalDate(rs, "effective_to"),
                DomainConfigurationProperties.current().requireValid(DomainConfigurationProperties.ACADEMIC_STATUS, rs.getString("status")),
                toInstant(rs, "created_at"), toInstant(rs, "updated_at"), rs.getLong("version"));
    }

    private static void appendSearch(StringBuilder where, List<Object> params, String q, String codeCol, String nameCol) {
        String trimmed = trimOrNull(q);
        if (trimmed != null) {
            String pattern = "%" + trimmed.toLowerCase(Locale.ROOT) + "%";
            where.append(" AND (lower(").append(codeCol).append(") LIKE ? OR lower(").append(nameCol).append(") LIKE ?)");
            params.add(pattern);
            params.add(pattern);
        }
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
        Date d = rs.getDate(col);
        return d == null ? null : d.toLocalDate();
    }
    private static Instant toInstant(ResultSet rs, String col) throws SQLException {
        Timestamp ts = rs.getTimestamp(col);
        return ts == null ? null : ts.toInstant();
    }
}
