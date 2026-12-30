package com.lms.exam.role.service;

import com.lms.exam.query.sql.JdbcUnifiedQueryBuilder;
import com.lms.exam.role.domain.AcademicStatus;
import com.lms.exam.role.dto.DepartmentDtos.CreateDepartmentRequest;
import com.lms.exam.role.dto.DepartmentDtos.DepartmentResponse;
import com.lms.exam.role.dto.DepartmentDtos.UpdateDepartmentRequest;
import com.lms.exam.role.exception.ApiException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
@Transactional
public class DepartmentService {
    private static final List<String> ALLOWED_TYPES = List.of("ACADEMIC", "ADMINISTRATIVE", "RESEARCH");

    private final JdbcTemplate jdbc;

    public DepartmentService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public DepartmentResponse createDepartment(UUID orgId, UUID actorId, UUID corrId, CreateDepartmentRequest req) {
        requireActiveUniversity(orgId, req.universityId());
        String code = normalizeCode(req.code());
        String name = requireTrimmed(req.name(), "Department name", 200);
        String shortName = req.shortName() == null || req.shortName().isBlank() ? code : req.shortName().trim();
        String deptType = normalizeType(req.departmentType());
        int displayOrder = req.displayOrder() == null ? 0 : req.displayOrder();
        UUID id = UUID.randomUUID();
        try {
            jdbc.update("""
                    INSERT INTO academic_departments (
                        id, organisation_id, university_id, code, name, short_name, department_type,
                        parent_department_id, head_of_department_user_id, contact_email, contact_phone,
                        building_location, established_year, display_order, description,
                        external_department_id, status, created_by, updated_by
                    ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
                    """, id, orgId, req.universityId(), code, name, shortName, deptType,
                    req.parentDepartmentId(), req.headOfDepartmentUserId(),
                    trimOrNull(req.contactEmail()), trimOrNull(req.contactPhone()),
                    trimOrNull(req.buildingLocation()), req.establishedYear(), displayOrder,
                    trimOrNull(req.description()), req.externalDepartmentId(), actorId, actorId);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("A department with this code already exists in the selected university");
        }
        return getDepartment(orgId, id);
    }

    public DepartmentResponse updateDepartment(UUID orgId, UUID id, UUID actorId, UUID corrId, UpdateDepartmentRequest req) {
        lockDepartment(orgId, id, req.version());
        String code = normalizeCode(req.code());
        String name = requireTrimmed(req.name(), "Department name", 200);
        String shortName = req.shortName() == null || req.shortName().isBlank() ? code : req.shortName().trim();
        String deptType = normalizeType(req.departmentType());
        int displayOrder = req.displayOrder() == null ? 0 : req.displayOrder();
        if (id.equals(req.parentDepartmentId())) {
            throw ApiException.badRequest("A department cannot be its own parent");
        }
        try {
            jdbc.update("""
                    UPDATE academic_departments SET
                        code = ?, name = ?, short_name = ?, department_type = ?,
                        parent_department_id = ?, head_of_department_user_id = ?,
                        contact_email = ?, contact_phone = ?, building_location = ?,
                        established_year = ?, display_order = ?, description = ?,
                        external_department_id = ?, updated_by = ?, version = version + 1
                    WHERE organisation_id = ? AND id = ?
                    """, code, name, shortName, deptType,
                    req.parentDepartmentId(), req.headOfDepartmentUserId(),
                    trimOrNull(req.contactEmail()), trimOrNull(req.contactPhone()),
                    trimOrNull(req.buildingLocation()), req.establishedYear(), displayOrder,
                    trimOrNull(req.description()), req.externalDepartmentId(), actorId, orgId, id);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("A department with this code already exists in the selected university");
        }
        return getDepartment(orgId, id);
    }

    public DepartmentResponse setDepartmentStatus(UUID orgId, UUID id, UUID actorId, UUID corrId,
                                                  long version, AcademicStatus status) {
        DepartmentResponse current = lockDepartment(orgId, id, version);
        if (current.status() == status) return current;
        jdbc.update("""
                UPDATE academic_departments
                SET status = ?, updated_by = ?, version = version + 1
                WHERE organisation_id = ? AND id = ?
                """, status.name(), actorId, orgId, id);
        return getDepartment(orgId, id);
    }

    @Transactional(readOnly = true)
    public Page<DepartmentResponse> listDepartments(UUID orgId, UUID universityId, AcademicStatus status,
                                                      String q, int page, int size) {
        long offset = (long) Math.max(page, 0) * Math.min(Math.max(size, 1), 200);
        int boundedSize = Math.min(Math.max(size, 1), 200);
        StringBuilder where = new StringBuilder(" WHERE d.organisation_id = ?");
        List<Object> params = new ArrayList<>(List.of(orgId));
        if (universityId != null) {
            where.append(" AND d.university_id = ?");
            params.add(universityId);
        }
        if (status != null) {
            where.append(" AND d.status = ?");
            params.add(status.name());
        }
        if (q != null && !q.isBlank()) {
            String pattern = "%" + JdbcUnifiedQueryBuilder.escapeLike(q.trim().toLowerCase(Locale.ROOT)) + "%";
            where.append(" AND (lower(d.code) LIKE ? ESCAPE '\\' OR lower(d.name) LIKE ? ESCAPE '\\')");
            params.add(pattern);
            params.add(pattern);
        }
        Long total = jdbc.queryForObject("SELECT COUNT(*) FROM academic_departments d" + where, Long.class, params.toArray());
        params.add(boundedSize);
        params.add(offset);
        List<DepartmentResponse> rows = jdbc.query("""
                SELECT d.*, u.name AS university_name
                FROM academic_departments d
                JOIN universities u ON u.id = d.university_id AND u.organisation_id = d.organisation_id
                """ + where + " ORDER BY d.display_order, lower(d.name), d.id LIMIT ? OFFSET ?", this::mapDepartment, params.toArray());
        return new PageImpl<>(rows, PageRequest.of(Math.max(page, 0), boundedSize), total == null ? 0 : total);
    }

    @Transactional(readOnly = true)
    public DepartmentResponse getDepartment(UUID orgId, UUID id) {
        List<DepartmentResponse> rows = jdbc.query("""
                SELECT d.*, u.name AS university_name
                FROM academic_departments d
                JOIN universities u ON u.id = d.university_id AND u.organisation_id = d.organisation_id
                WHERE d.organisation_id = ? AND d.id = ?
                """, this::mapDepartment, orgId, id);
        if (rows.isEmpty()) {
            throw ApiException.notFound("Department");
        }
        return rows.getFirst();
    }

    private DepartmentResponse lockDepartment(UUID orgId, UUID id, long version) {
        List<DepartmentResponse> rows = jdbc.query("""
                SELECT d.*, u.name AS university_name
                FROM academic_departments d
                JOIN universities u ON u.id = d.university_id AND u.organisation_id = d.organisation_id
                WHERE d.organisation_id = ? AND d.id = ?
                FOR UPDATE OF d
                """, this::mapDepartment, orgId, id);
        if (rows.isEmpty()) {
            throw ApiException.notFound("Department");
        }
        if (rows.getFirst().version() != version) {
            throw ApiException.conflict("Department has been modified by another user; reload and try again");
        }
        return rows.getFirst();
    }

    private void requireActiveUniversity(UUID orgId, UUID universityId) {
        List<String> statuses = jdbc.queryForList(
                "SELECT status FROM universities WHERE organisation_id = ? AND id = ?",
                String.class, orgId, universityId);
        if (statuses.isEmpty()) {
            throw ApiException.notFound("University");
        }
        if (!"ACTIVE".equals(statuses.getFirst())) {
            throw ApiException.badRequest("University is not ACTIVE");
        }
    }

    private String normalizeCode(String raw) {
        String code = requireTrimmed(raw, "Department code", 50).toUpperCase(Locale.ROOT);
        if (!code.matches("[A-Z0-9._-]+")) {
            throw ApiException.badRequest("Department code may contain only letters, numbers, '.', '_' and '-'");
        }
        return code;
    }

    private String normalizeType(String raw) {
        if (raw == null || raw.isBlank()) return "ACADEMIC";
        String upper = raw.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_TYPES.contains(upper)) {
            throw ApiException.badRequest("Department type must be one of: " + ALLOWED_TYPES);
        }
        return upper;
    }

    private String requireTrimmed(String raw, String field, int maxLength) {
        if (raw == null || raw.isBlank()) {
            throw ApiException.badRequest(field + " is required");
        }
        String trimmed = raw.trim();
        if (trimmed.length() > maxLength) {
            throw ApiException.badRequest(field + " must not exceed " + maxLength + " characters");
        }
        return trimmed;
    }

    private String trimOrNull(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim();
    }

    private DepartmentResponse mapDepartment(ResultSet rs, int rowNum) throws SQLException {
        return new DepartmentResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("university_id", UUID.class),
                rs.getString("university_name"),
                rs.getString("code"),
                rs.getString("name"),
                rs.getString("short_name"),
                rs.getString("department_type"),
                rs.getObject("parent_department_id", UUID.class),
                rs.getObject("head_of_department_user_id", UUID.class),
                rs.getString("contact_email"),
                rs.getString("contact_phone"),
                rs.getString("building_location"),
                (Integer) rs.getObject("established_year"),
                rs.getInt("display_order"),
                rs.getString("description"),
                rs.getObject("external_department_id", UUID.class),
                AcademicStatus.valueOf(rs.getString("status")),
                toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at")),
                rs.getLong("version")
        );
    }

    private static Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }
}
