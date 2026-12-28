package com.lms.exam.role.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.lms.exam.role.dto.UserDtos.PermissionPreviewResponse;
import com.lms.exam.role.dto.UserDtos.SaveUserProfileRequest;
import com.lms.exam.role.dto.UserDtos.UserAuditEventResponse;
import com.lms.exam.role.dto.UserDtos.UserProfileResponse;
import com.lms.exam.role.exception.ApiException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
@Transactional
public class UniversityUserService {
    private static final Set<String> ALLOWED_LOGIN_METHODS = Set.of("LOCAL", "SSO");
    private static final Set<String> ALLOWED_USER_TYPES = Set.of("ADMINISTRATIVE", "ACADEMIC", "EXAMINATION", "OTHER");
    private static final Set<String> ALLOWED_MEMBERSHIP_TYPES = Set.of("PERMANENT", "TEMPORARY");
    private static final Set<String> ALLOWED_SCOPES = Set.of("UNIVERSITY", "DEPARTMENT", "EXAMINATION");

    private final JdbcTemplate jdbc;
    private final ObjectMapper objectMapper;

    public UniversityUserService(JdbcTemplate jdbc, ObjectMapper objectMapper) {
        this.jdbc = jdbc;
        this.objectMapper = objectMapper;
    }

    public UserProfileResponse saveDraft(UUID orgId, UUID actorId, SaveUserProfileRequest req) {
        validateCommon(req, false);
        UUID id = createRecord(orgId, actorId, req, "DRAFT");
        audit(id, actorId, "DRAFT_SAVED", "Saved university user request as DRAFT");
        return getById(orgId, id);
    }

    public UserProfileResponse createAndSubmit(UUID orgId, UUID actorId, SaveUserProfileRequest req) {
        validateCommon(req, true);
        requireActiveUniversity(orgId, req.universityId());
        UUID id = createRecord(orgId, actorId, req, "PENDING_APPROVAL");
        upsertDepartments(id, req.universityId(), req.assignedDepartmentIds(), req.primaryDepartmentId(), actorId);
        audit(id, actorId, "SUBMITTED_FOR_APPROVAL", "Submitted university user creation request for approval");
        return getById(orgId, id);
    }

    public UserProfileResponse submitDraft(UUID orgId, UUID actorId, UUID id) {
        UserProfileResponse existing = getById(orgId, id);
        if (!"DRAFT".equals(existing.approvalStatus())) {
            throw ApiException.conflict("Only DRAFT requests can be submitted for approval");
        }
        jdbc.update("""
                UPDATE user_profiles
                SET approval_status = 'PENDING_APPROVAL',
                    updated_by = ?,
                    version = version + 1
                WHERE organisation_id = ? AND id = ?
                """, actorId, orgId, id);
        audit(id, actorId, "SUBMITTED_FOR_APPROVAL", "Submitted draft user request for approval");
        return getById(orgId, id);
    }

    @Transactional(readOnly = true)
    public UserProfileResponse getById(UUID orgId, UUID id) {
        List<UserProfileResponse> rows = jdbc.query("""
                SELECT * FROM user_profiles WHERE organisation_id = ? AND id = ?
                """, this::mapProfile, orgId, id);
        if (rows.isEmpty()) {
            throw ApiException.notFound("User profile");
        }
        return rows.getFirst();
    }

    @Transactional(readOnly = true)
    public List<UserProfileResponse> list(UUID orgId, UUID universityId) {
        return jdbc.query("""
                SELECT * FROM user_profiles
                WHERE organisation_id = ?
                  AND (CAST(? AS UUID) IS NULL OR university_id = ?)
                ORDER BY created_at DESC
                LIMIT 200
                """, this::mapProfile, orgId, universityId, universityId);
    }

    @Transactional(readOnly = true)
    public List<UserAuditEventResponse> auditHistory(UUID orgId, UUID userProfileId) {
        getById(orgId, userProfileId);
        return jdbc.query("""
                SELECT id, user_profile_id, actor_id, action, details, occurred_at
                FROM user_profile_audit_logs
                WHERE user_profile_id = ?
                ORDER BY occurred_at DESC
                """, (rs, i) -> new UserAuditEventResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("user_profile_id", UUID.class),
                rs.getObject("actor_id", UUID.class),
                rs.getString("action"),
                rs.getString("details"),
                toInstant(rs.getTimestamp("occurred_at"))
        ), userProfileId);
    }

    @Transactional(readOnly = true)
    public PermissionPreviewResponse previewPermissions(UUID universityId, List<UUID> roleIds) {
        if (roleIds == null || roleIds.isEmpty()) {
            return new PermissionPreviewResponse(universityId, List.of(), Set.of());
        }
        UUID[] idArray = roleIds.toArray(UUID[]::new);
        List<String> roleCodes = jdbc.queryForList(
                "SELECT code FROM tenant_roles WHERE id = ANY(?) ORDER BY code",
                String.class, (Object) idArray);
        Set<String> perms = new HashSet<>(jdbc.queryForList("""
                SELECT DISTINCT p.code
                FROM tenant_role_permissions rp
                JOIN tenant_permissions p ON p.id = rp.permission_id
                WHERE rp.role_id = ANY(?)
                ORDER BY p.code
                """, String.class, (Object) idArray));
        return new PermissionPreviewResponse(universityId, roleCodes, perms);
    }

    void validateCommon(SaveUserProfileRequest req, boolean strictSubmit) {
        String loginMethod = req.loginMethod().trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_LOGIN_METHODS.contains(loginMethod)) {
            throw ApiException.badRequest("Login method must be LOCAL or SSO");
        }
        String userType = req.userType().trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_USER_TYPES.contains(userType)) {
            throw ApiException.badRequest("Unsupported user type: " + userType);
        }
        String membershipType = req.membershipType().trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_MEMBERSHIP_TYPES.contains(membershipType)) {
            throw ApiException.badRequest("Membership type must be PERMANENT or TEMPORARY");
        }
        String roleScope = req.roleScope().trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_SCOPES.contains(roleScope)) {
            throw ApiException.badRequest("University user creation cannot grant PLATFORM or MULTI_UNIVERSITY scope");
        }
        if (req.membershipStartDate() != null && req.membershipEndDate() != null
                && !req.membershipEndDate().isAfter(req.membershipStartDate())) {
            throw ApiException.badRequest("Membership end date must be after start date");
        }
        if (req.roleEffectiveDate() != null && req.roleExpiryDate() != null
                && !req.roleExpiryDate().isAfter(req.roleEffectiveDate())) {
            throw ApiException.badRequest("Role expiry date must be after effective date");
        }
        if (req.accountExpiryDate() != null && req.membershipStartDate() != null
                && !req.accountExpiryDate().isAfter(req.membershipStartDate())) {
            throw ApiException.badRequest("Account expiry date must be after membership start date");
        }
        if (strictSubmit) {
            if (req.assignedRoleIds() == null || req.assignedRoleIds().isEmpty()) {
                throw ApiException.badRequest("At least one role assignment is required before submission");
            }
            if ("DEPARTMENT".equals(roleScope)
                    && (req.assignedDepartmentIds() == null || req.assignedDepartmentIds().isEmpty())) {
                throw ApiException.badRequest("Department assignment is required for DEPARTMENT-scoped roles");
            }
            if (req.primaryRoleId() != null && !req.assignedRoleIds().contains(req.primaryRoleId())) {
                throw ApiException.badRequest("Primary role must be one of the assigned roles");
            }
            if (req.primaryDepartmentId() != null
                    && (req.assignedDepartmentIds() == null || !req.assignedDepartmentIds().contains(req.primaryDepartmentId()))) {
                throw ApiException.badRequest("Primary department must be one of the assigned departments");
            }
        }
    }

    private UUID createRecord(UUID orgId, UUID actorId, SaveUserProfileRequest req, String approvalStatus) {
        UUID id = UUID.randomUUID();
        String displayName = (req.displayName() == null || req.displayName().isBlank())
                ? buildDisplayName(req.firstName(), req.middleName(), req.lastName())
                : req.displayName().trim();
        try {
            jdbc.update("""
                    INSERT INTO user_profiles (
                        id, organisation_id, university_id, username, login_method,
                        first_name, middle_name, last_name, display_name, official_email,
                        mobile_number, preferred_language, employee_id, designation,
                        user_type, membership_type, membership_start_date, membership_end_date,
                        is_primary_university, account_expiry_date, role_effective_date, role_expiry_date,
                        primary_department_id, primary_role_id, assigned_department_ids, assigned_role_ids,
                        role_scope, request_comments, approval_status, activation_status,
                        credential_provisioning_status, created_by, updated_by
                    ) VALUES (
                        ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?,
                        CAST(? AS jsonb), CAST(? AS jsonb), ?, ?, ?, 'PENDING', 'NOT_STARTED', ?, ?
                    )
                    """,
                    id, orgId, req.universityId(), req.username().trim().toLowerCase(Locale.ROOT),
                    req.loginMethod().trim().toUpperCase(Locale.ROOT),
                    req.firstName().trim(), trimOrNull(req.middleName()), req.lastName().trim(), displayName,
                    req.officialEmail().trim().toLowerCase(Locale.ROOT),
                    trimOrNull(req.mobileNumber()),
                    req.preferredLanguage() == null || req.preferredLanguage().isBlank() ? "en" : req.preferredLanguage().trim(),
                    trimOrNull(req.employeeId()), trimOrNull(req.designation()),
                    req.userType().trim().toUpperCase(Locale.ROOT),
                    req.membershipType().trim().toUpperCase(Locale.ROOT),
                    toSqlDate(req.membershipStartDate()), toSqlDate(req.membershipEndDate()),
                    req.primaryUniversity(), toSqlDate(req.accountExpiryDate()),
                    toSqlDate(req.roleEffectiveDate()), toSqlDate(req.roleExpiryDate()),
                    req.primaryDepartmentId(), req.primaryRoleId(),
                    toJson(req.assignedDepartmentIds()), toJson(req.assignedRoleIds()),
                    req.roleScope().trim().toUpperCase(Locale.ROOT),
                    trimOrNull(req.requestComments()), approvalStatus, actorId, actorId);
        } catch (DuplicateKeyException ex) {
            throw ApiException.conflict("Username, official email, or employee ID already exists");
        }
        return id;
    }

    private void upsertDepartments(UUID profileId, UUID universityId, List<UUID> deptIds, UUID primaryDeptId, UUID actorId) {
        if (deptIds == null) return;
        for (UUID deptId : deptIds) {
            boolean isPrimary = deptId.equals(primaryDeptId);
            jdbc.update("""
                    INSERT INTO user_department_memberships (
                        user_profile_id, university_id, department_id, is_primary, status, assigned_by
                    ) VALUES (?, ?, ?, ?, 'PENDING', ?)
                    ON CONFLICT (user_profile_id, department_id) DO NOTHING
                    """, profileId, universityId, deptId, isPrimary, actorId);
        }
    }

    private void requireActiveUniversity(UUID orgId, UUID universityId) {
        List<String> statuses = jdbc.queryForList(
                "SELECT status FROM universities WHERE organisation_id = ? AND id = ?",
                String.class, orgId, universityId);
        if (statuses.isEmpty()) {
            throw ApiException.notFound("University");
        }
        if (!"ACTIVE".equals(statuses.getFirst())) {
            throw ApiException.badRequest("Only ACTIVE universities can receive new user assignments");
        }
    }

    private void audit(UUID profileId, UUID actorId, String action, String details) {
        jdbc.update("""
                INSERT INTO user_profile_audit_logs (user_profile_id, actor_id, action, details)
                VALUES (?, ?, ?, ?)
                """, profileId, actorId, action, details);
    }

    private String buildDisplayName(String first, String middle, String last) {
        StringBuilder sb = new StringBuilder(first.trim());
        if (middle != null && !middle.isBlank()) sb.append(' ').append(middle.trim());
        sb.append(' ').append(last.trim());
        return sb.toString();
    }

    private String toJson(List<UUID> ids) {
        try {
            return objectMapper.writeValueAsString(ids == null ? List.of() : ids);
        } catch (JsonProcessingException e) {
            return "[]";
        }
    }

    private String trimOrNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private Date toSqlDate(LocalDate d) {
        return d == null ? null : Date.valueOf(d);
    }

    private LocalDate toLocalDate(Date d) {
        return d == null ? null : d.toLocalDate();
    }

    private Instant toInstant(Timestamp ts) {
        return ts == null ? null : ts.toInstant();
    }

    private UserProfileResponse mapProfile(ResultSet rs, int rowNum) throws SQLException {
        return new UserProfileResponse(
                rs.getObject("id", UUID.class),
                rs.getObject("auth_user_id", UUID.class),
                rs.getObject("organisation_id", UUID.class),
                rs.getObject("university_id", UUID.class),
                rs.getString("username"),
                rs.getString("login_method"),
                rs.getString("first_name"),
                rs.getString("middle_name"),
                rs.getString("last_name"),
                rs.getString("display_name"),
                rs.getString("official_email"),
                rs.getString("mobile_number"),
                rs.getString("preferred_language"),
                rs.getString("employee_id"),
                rs.getString("designation"),
                rs.getString("user_type"),
                rs.getString("role_scope"),
                rs.getString("membership_type"),
                toLocalDate(rs.getDate("membership_start_date")),
                toLocalDate(rs.getDate("membership_end_date")),
                rs.getBoolean("is_primary_university"),
                toLocalDate(rs.getDate("account_expiry_date")),
                toLocalDate(rs.getDate("role_effective_date")),
                toLocalDate(rs.getDate("role_expiry_date")),
                rs.getObject("primary_department_id", UUID.class),
                rs.getObject("primary_role_id", UUID.class),
                rs.getString("approval_status"),
                rs.getString("activation_status"),
                rs.getString("credential_provisioning_status"),
                rs.getString("request_comments"),
                rs.getObject("created_by", UUID.class),
                toInstant(rs.getTimestamp("created_at")),
                toInstant(rs.getTimestamp("updated_at")),
                rs.getLong("version")
        );
    }
}
