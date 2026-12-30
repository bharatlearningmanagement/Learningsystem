package com.lms.exam.role.query;

import com.lms.exam.query.metadata.DropdownSource;
import com.lms.exam.query.metadata.FieldMetadata;
import com.lms.exam.query.metadata.ResourceQuerySchema;
import com.lms.exam.query.model.ExportFormat;
import com.lms.exam.query.model.FilterDataType;
import com.lms.exam.query.model.SortDirection;
import com.lms.exam.query.sql.ColumnMapping;
import com.lms.exam.query.sql.SqlValueType;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.Set;

@Component
public class RoleQuerySchemas {

    public static final String RES_USERS = "users";
    public static final String RES_DEPARTMENTS = "departments";
    public static final String RES_ROLES = "roles";
    public static final String RES_PERMISSIONS = "permissions";
    public static final String RES_ROLE_MAPPINGS = "role-mappings";
    public static final String RES_APPROVALS = "approvals";

    private static final String ROLE_CODES_EXPR =
            "COALESCE((SELECT STRING_AGG(tr.code, ', ' ORDER BY tr.code) " +
                    "FROM role_management.user_university_role_assignments ura " +
                    "JOIN role_management.tenant_roles tr ON tr.id = ura.role_id " +
                    "WHERE ura.assignment_id = a.id AND ura.status = 'ACTIVE'), '')";

    public record ResourceDefinition(
            ResourceQuerySchema schema,
            Map<String, ColumnMapping> columns,
            String baseSelectSql,
            String baseFromSql,
            String pkExpression
    ) {}

    private final Map<String, ResourceDefinition> definitions;

    public RoleQuerySchemas() {
        var usersDef = new ResourceDefinition(
                new ResourceQuerySchema(
                        RES_USERS, "University Users", "createdAt", SortDirection.DESC, false,
                        Set.of(ExportFormat.CSV, ExportFormat.XLSX, ExportFormat.PDF),
                        List.of(
                                FieldMetadata.builder("username", "Username", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("displayName", "Full Name", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("officialEmail", "Email ID", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("mobileNumber", "Mobile", FilterDataType.TEXT).searchable(true).sortable(false).build(),
                                FieldMetadata.builder("employeeId", "Employee ID", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("designation", "Designation", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("universityId", "University", FilterDataType.REFERENCE)
                                        .dropdownSource(new DropdownSource("/api/v1/academic/universities", "id", "name", null, null))
                                        .build(),
                                FieldMetadata.builder("universityName", "University Name", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("primaryDepartmentId", "Department", FilterDataType.REFERENCE)
                                        .dropdownSource(new DropdownSource("/api/v1/departments", "id", "name", "universityId", "universityId"))
                                        .build(),
                                FieldMetadata.builder("departmentName", "Department Name", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("primaryRoleId", "Role", FilterDataType.REFERENCE)
                                        .dropdownSource(new DropdownSource("/api/v1/tenant/roles", "id", "name", "universityId", "universityId"))
                                        .build(),
                                FieldMetadata.builder("roleCode", "Role Code", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("userType", "User Type", FilterDataType.ENUM)
                                        .enumValues(List.of("ADMINISTRATIVE", "ACADEMIC", "EXAMINATION", "OTHER")).build(),
                                FieldMetadata.builder("membershipType", "Membership Type", FilterDataType.ENUM)
                                        .enumValues(List.of("PERMANENT", "TEMPORARY")).build(),
                                FieldMetadata.builder("roleScope", "Role Scope", FilterDataType.ENUM)
                                        .enumValues(List.of("PLATFORM", "MULTI_UNIVERSITY", "UNIVERSITY", "DEPARTMENT", "EXAMINATION")).build(),
                                FieldMetadata.builder("approvalStatus", "Approval Status", FilterDataType.ENUM)
                                        .enumValues(List.of("DRAFT", "PENDING_APPROVAL", "APPROVED", "REJECTED")).build(),
                                FieldMetadata.builder("activationStatus", "Account Status", FilterDataType.ENUM)
                                        .enumValues(List.of("PENDING", "ACTIVE", "INACTIVE", "SUSPENDED")).build(),
                                FieldMetadata.builder("accountExpiryDate", "Account Expiry Date", FilterDataType.DATE).dateRangeSupported(true).build(),
                                FieldMetadata.builder("roleEffectiveDate", "Role Effective Date", FilterDataType.DATE).dateRangeSupported(true).build(),
                                FieldMetadata.builder("createdAt", "Created Date", FilterDataType.DATE_TIME).dateRangeSupported(true).build(),
                                FieldMetadata.builder("updatedAt", "Updated Date", FilterDataType.DATE_TIME).dateRangeSupported(true).build()
                        )
                ),
                Map.ofEntries(
                        Map.entry("username", new ColumnMapping("username", "p.username", SqlValueType.TEXT)),
                        Map.entry("displayName", new ColumnMapping("displayName", "p.display_name", SqlValueType.TEXT)),
                        Map.entry("officialEmail", new ColumnMapping("officialEmail", "p.official_email", SqlValueType.TEXT)),
                        Map.entry("mobileNumber", new ColumnMapping("mobileNumber", "p.mobile_number", SqlValueType.TEXT)),
                        Map.entry("employeeId", new ColumnMapping("employeeId", "p.employee_id", SqlValueType.TEXT)),
                        Map.entry("designation", new ColumnMapping("designation", "p.designation", SqlValueType.TEXT)),
                        Map.entry("universityId", new ColumnMapping("universityId", "p.university_id", SqlValueType.UUID)),
                        Map.entry("universityName", new ColumnMapping("universityName", "u.name", SqlValueType.TEXT)),
                        Map.entry("primaryDepartmentId", new ColumnMapping("primaryDepartmentId", "p.primary_department_id", SqlValueType.UUID)),
                        Map.entry("departmentName", new ColumnMapping("departmentName", "d.name", SqlValueType.TEXT)),
                        Map.entry("primaryRoleId", new ColumnMapping("primaryRoleId", "p.primary_role_id", SqlValueType.UUID)),
                        Map.entry("roleCode", new ColumnMapping("roleCode", "r.code", SqlValueType.TEXT)),
                        Map.entry("userType", new ColumnMapping("userType", "p.user_type", SqlValueType.TEXT)),
                        Map.entry("membershipType", new ColumnMapping("membershipType", "p.membership_type", SqlValueType.TEXT)),
                        Map.entry("roleScope", new ColumnMapping("roleScope", "p.role_scope", SqlValueType.TEXT)),
                        Map.entry("approvalStatus", new ColumnMapping("approvalStatus", "p.approval_status", SqlValueType.TEXT)),
                        Map.entry("activationStatus", new ColumnMapping("activationStatus", "p.activation_status", SqlValueType.TEXT)),
                        Map.entry("accountExpiryDate", new ColumnMapping("accountExpiryDate", "p.account_expiry_date", SqlValueType.LOCAL_DATE)),
                        Map.entry("roleEffectiveDate", new ColumnMapping("roleEffectiveDate", "p.role_effective_date", SqlValueType.LOCAL_DATE)),
                        Map.entry("createdAt", new ColumnMapping("createdAt", "p.created_at", SqlValueType.TIMESTAMPTZ)),
                        Map.entry("updatedAt", new ColumnMapping("updatedAt", "p.updated_at", SqlValueType.TIMESTAMPTZ))
                ),
                """
                SELECT p.id, p.auth_user_id AS "authUserId", p.organisation_id AS "organisationId",
                       p.university_id AS "universityId", u.name AS "universityName",
                       p.username, p.login_method AS "loginMethod",
                       p.first_name AS "firstName", p.middle_name AS "middleName", p.last_name AS "lastName",
                       p.display_name AS "displayName", p.official_email AS "officialEmail",
                       p.mobile_number AS "mobileNumber", p.employee_id AS "employeeId", p.designation,
                       p.user_type AS "userType", p.membership_type AS "membershipType",
                       p.account_expiry_date AS "accountExpiryDate", p.role_effective_date AS "roleEffectiveDate",
                       p.primary_department_id AS "primaryDepartmentId", d.name AS "departmentName",
                       p.primary_role_id AS "primaryRoleId", r.code AS "roleCode", r.name AS "roleName",
                       p.role_scope AS "roleScope", p.approval_status AS "approvalStatus",
                       p.activation_status AS "activationStatus",
                       p.credential_provisioning_status AS "credentialProvisioningStatus",
                       p.created_at AS "createdAt", p.updated_at AS "updatedAt"
                """,
                """
                FROM role_management.user_profiles p
                LEFT JOIN role_management.universities u ON u.id = p.university_id
                LEFT JOIN role_management.academic_departments d ON d.id = p.primary_department_id
                LEFT JOIN role_management.tenant_roles r ON r.id = p.primary_role_id
                """,
                "p.id"
        );

        var departmentsDef = new ResourceDefinition(
                new ResourceQuerySchema(
                        RES_DEPARTMENTS, "Department Management", "name", SortDirection.ASC, false,
                        Set.of(ExportFormat.CSV, ExportFormat.XLSX, ExportFormat.PDF),
                        List.of(
                                FieldMetadata.builder("name", "Department Name", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("code", "Department Code", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("shortName", "Short Name", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("universityId", "University", FilterDataType.REFERENCE)
                                        .dropdownSource(new DropdownSource("/api/v1/academic/universities", "id", "name", null, null))
                                        .build(),
                                FieldMetadata.builder("universityName", "University Name", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("departmentType", "Department Type", FilterDataType.ENUM)
                                        .enumValues(List.of("ACADEMIC", "ADMINISTRATIVE", "RESEARCH")).build(),
                                FieldMetadata.builder("status", "Status", FilterDataType.ENUM)
                                        .enumValues(List.of("ACTIVE", "INACTIVE", "SUSPENDED")).build(),
                                FieldMetadata.builder("establishedYear", "Established Year", FilterDataType.NUMBER).build(),
                                FieldMetadata.builder("contactEmail", "Contact Email", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("buildingLocation", "Building Location", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("description", "Description", FilterDataType.TEXT).searchable(true).sortable(false).build(),
                                FieldMetadata.builder("createdAt", "Created Date", FilterDataType.DATE_TIME).dateRangeSupported(true).build(),
                                FieldMetadata.builder("updatedAt", "Updated Date", FilterDataType.DATE_TIME).dateRangeSupported(true).build()
                        )
                ),
                Map.ofEntries(
                        Map.entry("name", new ColumnMapping("name", "d.name", SqlValueType.TEXT)),
                        Map.entry("code", new ColumnMapping("code", "d.code", SqlValueType.TEXT)),
                        Map.entry("shortName", new ColumnMapping("shortName", "d.short_name", SqlValueType.TEXT)),
                        Map.entry("universityId", new ColumnMapping("universityId", "d.university_id", SqlValueType.UUID)),
                        Map.entry("universityName", new ColumnMapping("universityName", "u.name", SqlValueType.TEXT)),
                        Map.entry("departmentType", new ColumnMapping("departmentType", "d.department_type", SqlValueType.TEXT)),
                        Map.entry("status", new ColumnMapping("status", "d.status", SqlValueType.TEXT)),
                        Map.entry("establishedYear", new ColumnMapping("establishedYear", "d.established_year", SqlValueType.INTEGER)),
                        Map.entry("contactEmail", new ColumnMapping("contactEmail", "d.contact_email", SqlValueType.TEXT)),
                        Map.entry("buildingLocation", new ColumnMapping("buildingLocation", "d.building_location", SqlValueType.TEXT)),
                        Map.entry("description", new ColumnMapping("description", "d.description", SqlValueType.TEXT)),
                        Map.entry("createdAt", new ColumnMapping("createdAt", "d.created_at", SqlValueType.TIMESTAMPTZ)),
                        Map.entry("updatedAt", new ColumnMapping("updatedAt", "d.updated_at", SqlValueType.TIMESTAMPTZ))
                ),
                """
                SELECT d.id, d.organisation_id AS "organisationId", d.university_id AS "universityId",
                       u.name AS "universityName", d.code, d.name, d.short_name AS "shortName",
                       d.department_type AS "departmentType", d.parent_department_id AS "parentDepartmentId",
                       d.head_of_department_user_id AS "headOfDepartmentUserId",
                       d.contact_email AS "contactEmail", d.contact_phone AS "contactPhone",
                       d.building_location AS "buildingLocation", d.established_year AS "establishedYear",
                       d.display_order AS "displayOrder", d.description, d.status,
                       d.created_at AS "createdAt", d.updated_at AS "updatedAt", d.version
                """,
                """
                FROM role_management.academic_departments d
                LEFT JOIN role_management.universities u ON u.id = d.university_id
                """,
                "d.id"
        );

        var rolesDef = new ResourceDefinition(
                new ResourceQuerySchema(
                        RES_ROLES, "Role Management", "code", SortDirection.ASC, false,
                        Set.of(ExportFormat.CSV, ExportFormat.XLSX, ExportFormat.PDF),
                        List.of(
                                FieldMetadata.builder("code", "Role Code", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("name", "Role Name", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("description", "Description", FilterDataType.TEXT).searchable(true).sortable(false).build(),
                                FieldMetadata.builder("scopeLevel", "Scope Level", FilterDataType.ENUM)
                                        .enumValues(List.of("PLATFORM", "MULTI_UNIVERSITY", "UNIVERSITY", "DEPARTMENT", "EXAMINATION")).build(),
                                FieldMetadata.builder("universityId", "University", FilterDataType.REFERENCE)
                                        .dropdownSource(new DropdownSource("/api/v1/academic/universities", "id", "name", null, null)).build(),
                                FieldMetadata.builder("universityName", "University Name", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("systemRole", "System Role", FilterDataType.BOOLEAN).build(),
                                FieldMetadata.builder("status", "Role Status", FilterDataType.ENUM)
                                        .enumValues(List.of("ACTIVE", "INACTIVE")).build(),
                                FieldMetadata.builder("createdAt", "Created Date", FilterDataType.DATE_TIME).dateRangeSupported(true).build(),
                                FieldMetadata.builder("updatedAt", "Updated Date", FilterDataType.DATE_TIME).dateRangeSupported(true).build()
                        )
                ),
                Map.ofEntries(
                        Map.entry("code", new ColumnMapping("code", "r.code", SqlValueType.TEXT)),
                        Map.entry("name", new ColumnMapping("name", "r.name", SqlValueType.TEXT)),
                        Map.entry("description", new ColumnMapping("description", "r.description", SqlValueType.TEXT)),
                        Map.entry("scopeLevel", new ColumnMapping("scopeLevel", "r.scope_level", SqlValueType.TEXT)),
                        Map.entry("universityId", new ColumnMapping("universityId", "r.university_id", SqlValueType.UUID)),
                        Map.entry("universityName", new ColumnMapping("universityName", "COALESCE(u.name, 'Global System')", SqlValueType.TEXT)),
                        Map.entry("systemRole", new ColumnMapping("systemRole", "r.is_system_role", SqlValueType.BOOLEAN)),
                        Map.entry("status", new ColumnMapping("status", "r.status", SqlValueType.TEXT)),
                        Map.entry("createdAt", new ColumnMapping("createdAt", "r.created_at", SqlValueType.TIMESTAMPTZ)),
                        Map.entry("updatedAt", new ColumnMapping("updatedAt", "r.updated_at", SqlValueType.TIMESTAMPTZ))
                ),
                """
                SELECT r.id, r.code, r.name, r.description, r.scope_level AS "scopeLevel",
                       r.university_id AS "universityId", COALESCE(u.name, 'Global System') AS "universityName",
                       r.is_system_role AS "systemRole", r.status,
                       COALESCE((SELECT STRING_AGG(tp.code, ', ' ORDER BY tp.code)
                                 FROM role_management.tenant_role_permissions trp
                                 JOIN role_management.tenant_permissions tp ON tp.id = trp.permission_id
                                 WHERE trp.role_id = r.id), '') AS "permissions",
                       r.created_at AS "createdAt", r.updated_at AS "updatedAt"
                """,
                """
                FROM role_management.tenant_roles r
                LEFT JOIN role_management.universities u ON u.id = r.university_id
                """,
                "r.id"
        );

        var permsDef = new ResourceDefinition(
                new ResourceQuerySchema(
                        RES_PERMISSIONS, "Permissions Catalogue", "category", SortDirection.ASC, false,
                        Set.of(ExportFormat.CSV, ExportFormat.XLSX, ExportFormat.PDF),
                        List.of(
                                FieldMetadata.builder("code", "Permission Code", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("name", "Permission Name", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("category", "Category", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("scopeLevel", "Scope Level", FilterDataType.ENUM)
                                        .enumValues(List.of("PLATFORM", "MULTI_UNIVERSITY", "UNIVERSITY", "DEPARTMENT", "EXAMINATION")).build(),
                                FieldMetadata.builder("sensitive", "Sensitive", FilterDataType.BOOLEAN).build(),
                                FieldMetadata.builder("description", "Description", FilterDataType.TEXT).searchable(true).sortable(false).build(),
                                FieldMetadata.builder("createdAt", "Created Date", FilterDataType.DATE_TIME).dateRangeSupported(true).build()
                        )
                ),
                Map.ofEntries(
                        Map.entry("code", new ColumnMapping("code", "p.code", SqlValueType.TEXT)),
                        Map.entry("name", new ColumnMapping("name", "p.name", SqlValueType.TEXT)),
                        Map.entry("category", new ColumnMapping("category", "p.category", SqlValueType.TEXT)),
                        Map.entry("scopeLevel", new ColumnMapping("scopeLevel", "p.scope_level", SqlValueType.TEXT)),
                        Map.entry("sensitive", new ColumnMapping("sensitive", "p.is_sensitive", SqlValueType.BOOLEAN)),
                        Map.entry("description", new ColumnMapping("description", "p.description", SqlValueType.TEXT)),
                        Map.entry("createdAt", new ColumnMapping("createdAt", "p.created_at", SqlValueType.TIMESTAMPTZ))
                ),
                """
                SELECT p.id, p.code, p.name, p.category, p.scope_level AS "scopeLevel",
                       p.description, p.is_sensitive AS "sensitive", p.created_at AS "createdAt"
                """,
                "FROM role_management.tenant_permissions p",
                "p.id"
        );

        var mappingsDef = new ResourceDefinition(
                new ResourceQuerySchema(
                        RES_ROLE_MAPPINGS, "User Role Mappings", "assignedAt", SortDirection.DESC, false,
                        Set.of(ExportFormat.CSV, ExportFormat.XLSX, ExportFormat.PDF),
                        List.of(
                                FieldMetadata.builder("userId", "User ID", FilterDataType.REFERENCE).build(),
                                FieldMetadata.builder("universityId", "University", FilterDataType.REFERENCE)
                                        .dropdownSource(new DropdownSource("/api/v1/academic/universities", "id", "name", null, null)).build(),
                                FieldMetadata.builder("universityName", "University Name", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("universityCode", "University Code", FilterDataType.TEXT).searchable(true).build(),
                                FieldMetadata.builder("roleCodes", "Assigned Roles", FilterDataType.TEXT).searchable(true).sortable(false).build(),
                                FieldMetadata.builder("status", "Membership Status", FilterDataType.ENUM)
                                        .enumValues(List.of("ACTIVE", "SUSPENDED", "REVOKED")).build(),
                                FieldMetadata.builder("isDefault", "Default University", FilterDataType.BOOLEAN).build(),
                                FieldMetadata.builder("assignedAt", "Assigned Date", FilterDataType.DATE_TIME).dateRangeSupported(true).build(),
                                FieldMetadata.builder("createdAt", "Created Date", FilterDataType.DATE_TIME).dateRangeSupported(true).build()
                        )
                ),
                Map.ofEntries(
                        Map.entry("userId", new ColumnMapping("userId", "a.user_id", SqlValueType.UUID)),
                        Map.entry("universityId", new ColumnMapping("universityId", "a.university_id", SqlValueType.UUID)),
                        Map.entry("universityName", new ColumnMapping("universityName", "u.name", SqlValueType.TEXT)),
                        Map.entry("universityCode", new ColumnMapping("universityCode", "u.code", SqlValueType.TEXT)),
                        Map.entry("roleCodes", new ColumnMapping("roleCodes", ROLE_CODES_EXPR, SqlValueType.TEXT)),
                        Map.entry("status", new ColumnMapping("status", "a.status", SqlValueType.TEXT)),
                        Map.entry("isDefault", new ColumnMapping("isDefault", "a.is_default", SqlValueType.BOOLEAN)),
                        Map.entry("assignedAt", new ColumnMapping("assignedAt", "a.assigned_at", SqlValueType.TIMESTAMPTZ)),
                        Map.entry("createdAt", new ColumnMapping("createdAt", "a.created_at", SqlValueType.TIMESTAMPTZ))
                ),
                """
                SELECT a.id, a.user_id AS "userId", a.university_id AS "universityId",
                       u.code AS "universityCode", u.name AS "universityName",
                       u.tenant_key AS "tenantKey", a.status, a.is_default AS "isDefault",
                       %s AS "roleCodes",
                       a.assigned_by AS "assignedBy", a.assigned_at AS "assignedAt",
                       a.created_at AS "createdAt", a.updated_at AS "updatedAt"
                """.formatted(ROLE_CODES_EXPR),
                """
                FROM role_management.user_university_assignments a
                JOIN role_management.universities u ON u.id = a.university_id
                """,
                "a.id"
        );

        var approvalsDef = new ResourceDefinition(
                new ResourceQuerySchema(
                        RES_APPROVALS, "Approval Workflows", "submittedAt", SortDirection.DESC, false,
                        Set.of(ExportFormat.CSV, ExportFormat.XLSX, ExportFormat.PDF),
                        List.of(
                                FieldMetadata.builder("entityType", "Request Type", FilterDataType.ENUM)
                                        .enumValues(List.of("QUESTION", "QUESTION_PAPER", "EXAMINATION", "ASSESSMENT_SCHEME", "ENROLMENT", "USER", "DEPARTMENT", "ROLE")).build(),
                                FieldMetadata.builder("entityId", "Request Entity ID", FilterDataType.REFERENCE).searchable(true).build(),
                                FieldMetadata.builder("currentStage", "Current Stage", FilterDataType.ENUM)
                                        .enumValues(List.of("FACULTY_DRAFT", "DEPARTMENT_REVIEW", "EXAM_CONTROLLER_REVIEW", "UNIVERSITY_ADMIN_APPROVAL", "PUBLISHED", "RETURNED")).build(),
                                FieldMetadata.builder("status", "Approval Status", FilterDataType.ENUM)
                                        .enumValues(List.of("PENDING", "IN_REVIEW", "APPROVED", "REJECTED", "RETURNED")).build(),
                                FieldMetadata.builder("submittedBy", "Submitted By", FilterDataType.REFERENCE).build(),
                                FieldMetadata.builder("decidedBy", "Decided By", FilterDataType.REFERENCE).build(),
                                FieldMetadata.builder("submittedAt", "Submitted Date", FilterDataType.DATE_TIME).dateRangeSupported(true).build(),
                                FieldMetadata.builder("decidedAt", "Decision Date", FilterDataType.DATE_TIME).dateRangeSupported(true).build(),
                                FieldMetadata.builder("createdAt", "Created Date", FilterDataType.DATE_TIME).dateRangeSupported(true).build(),
                                FieldMetadata.builder("updatedAt", "Updated Date", FilterDataType.DATE_TIME).dateRangeSupported(true).build()
                        )
                ),
                Map.ofEntries(
                        Map.entry("entityType", new ColumnMapping("entityType", "w.entity_type", SqlValueType.TEXT)),
                        Map.entry("entityId", new ColumnMapping("entityId", "w.entity_id", SqlValueType.UUID)),
                        Map.entry("currentStage", new ColumnMapping("currentStage", "w.current_stage", SqlValueType.TEXT)),
                        Map.entry("status", new ColumnMapping("status", "w.status", SqlValueType.TEXT)),
                        Map.entry("submittedBy", new ColumnMapping("submittedBy", "w.submitted_by", SqlValueType.UUID)),
                        Map.entry("decidedBy", new ColumnMapping("decidedBy", "w.decided_by", SqlValueType.UUID)),
                        Map.entry("submittedAt", new ColumnMapping("submittedAt", "w.submitted_at", SqlValueType.TIMESTAMPTZ)),
                        Map.entry("decidedAt", new ColumnMapping("decidedAt", "w.decided_at", SqlValueType.TIMESTAMPTZ)),
                        Map.entry("createdAt", new ColumnMapping("createdAt", "w.created_at", SqlValueType.TIMESTAMPTZ)),
                        Map.entry("updatedAt", new ColumnMapping("updatedAt", "w.updated_at", SqlValueType.TIMESTAMPTZ))
                ),
                """
                SELECT w.id, w.organisation_id AS "organisationId", w.entity_type AS "entityType",
                       w.entity_id AS "entityId", w.current_stage AS "currentStage", w.status,
                       w.submitted_by AS "submittedBy", w.submitted_at AS "submittedAt",
                       w.decided_by AS "decidedBy", w.decided_at AS "decidedAt",
                       w.created_at AS "createdAt", w.updated_at AS "updatedAt", w.version
                """,
                "FROM role_management.approval_workflows w",
                "w.id"
        );

        this.definitions = Map.of(
                RES_USERS, usersDef,
                RES_DEPARTMENTS, departmentsDef,
                RES_ROLES, rolesDef,
                RES_PERMISSIONS, permsDef,
                RES_ROLE_MAPPINGS, mappingsDef,
                RES_APPROVALS, approvalsDef
        );
    }

    public ResourceDefinition getRequired(String resourceKey) {
        ResourceDefinition def = definitions.get(resourceKey);
        if (def == null) {
            throw new IllegalArgumentException("Unknown role-management query resource: " + resourceKey);
        }
        return def;
    }
}
