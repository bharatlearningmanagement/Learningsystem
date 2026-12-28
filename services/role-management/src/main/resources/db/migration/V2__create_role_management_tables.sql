-- =========================================================================
-- V2: Full DDL for role_management schema in role_db
-- Consolidates role-management owned tables from exam-management migrations
-- V21, V28, V30, V33, and V37 so role-management-service starts cleanly
-- against a fresh role_db while preserving all PKs, constraints, and seeds.
-- =========================================================================

SET search_path TO role_management;

-- 1. Reference universities table (synced/replicated from platform master)
CREATE TABLE IF NOT EXISTS universities (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    tenant_key VARCHAR(100) NOT NULL,
    code VARCHAR(50) NOT NULL,
    name VARCHAR(200) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_universities_id_org UNIQUE (id, organisation_id),
    CONSTRAINT chk_universities_status CHECK (
        status IN ('PENDING', 'ACTIVE', 'INACTIVE', 'SUSPENDED', 'DISABLED')
    ),
    CONSTRAINT chk_universities_tenant_key_not_blank CHECK (btrim(tenant_key) <> '')
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_universities_tenant_key
    ON universities (lower(tenant_key));

-- 2. Hierarchical academic_departments (V21 + V33)
CREATE TABLE IF NOT EXISTS academic_departments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    university_id UUID NOT NULL,
    code VARCHAR(50) NOT NULL,
    name VARCHAR(200) NOT NULL,
    short_name VARCHAR(50),
    department_type VARCHAR(30) NOT NULL DEFAULT 'ACADEMIC',
    parent_department_id UUID,
    head_of_department_user_id UUID,
    contact_email VARCHAR(150),
    contact_phone VARCHAR(30),
    building_location VARCHAR(150),
    established_year INTEGER,
    display_order INTEGER NOT NULL DEFAULT 0,
    description TEXT,
    external_department_id UUID,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by UUID NOT NULL,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_academic_departments_university
        FOREIGN KEY (university_id, organisation_id)
        REFERENCES universities (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT uq_academic_departments_id_org_uni UNIQUE (id, organisation_id, university_id),
    CONSTRAINT uq_academic_departments_id_org UNIQUE (id, organisation_id),
    CONSTRAINT chk_academic_departments_code_not_blank CHECK (btrim(code) <> ''),
    CONSTRAINT chk_academic_departments_name_not_blank CHECK (btrim(name) <> ''),
    CONSTRAINT chk_academic_departments_status CHECK (status IN ('ACTIVE', 'INACTIVE', 'SUSPENDED')),
    CONSTRAINT chk_academic_departments_type CHECK (department_type IN ('ACADEMIC', 'ADMINISTRATIVE', 'RESEARCH')),
    CONSTRAINT chk_academic_departments_not_self_parent CHECK (parent_department_id IS NULL OR parent_department_id <> id),
    CONSTRAINT chk_academic_departments_version CHECK (version >= 0),
    CONSTRAINT fk_academic_departments_parent
        FOREIGN KEY (parent_department_id, organisation_id, university_id)
        REFERENCES academic_departments (id, organisation_id, university_id) ON DELETE RESTRICT
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_academic_departments_uni_code
    ON academic_departments (organisation_id, university_id, lower(code));
CREATE INDEX IF NOT EXISTS idx_academic_departments_uni_status
    ON academic_departments (organisation_id, university_id, status, lower(name));
CREATE INDEX IF NOT EXISTS idx_academic_departments_parent
    ON academic_departments (parent_department_id) WHERE parent_department_id IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_academic_departments_uni_type_status
    ON academic_departments (university_id, department_type, status);

-- 3. User-University Assignments & History (V30)
CREATE TABLE IF NOT EXISTS user_university_assignments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    university_id UUID NOT NULL,
    organisation_id UUID NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    assigned_by UUID NOT NULL,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    suspended_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ,
    revoked_by UUID,
    reason VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_uua_university
        FOREIGN KEY (university_id, organisation_id)
        REFERENCES universities (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT chk_uua_status CHECK (status IN ('ACTIVE', 'SUSPENDED', 'REVOKED')),
    CONSTRAINT chk_uua_version CHECK (version >= 0)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_uua_active_user_university
    ON user_university_assignments (user_id, university_id)
    WHERE status IN ('ACTIVE', 'SUSPENDED');
CREATE INDEX IF NOT EXISTS idx_uua_user_status
    ON user_university_assignments (user_id, status, university_id);
CREATE INDEX IF NOT EXISTS idx_uua_university_status
    ON user_university_assignments (university_id, status, user_id);

CREATE TABLE IF NOT EXISTS user_university_assignment_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    assignment_id UUID NOT NULL REFERENCES user_university_assignments(id) ON DELETE RESTRICT,
    user_id UUID NOT NULL,
    university_id UUID NOT NULL,
    organisation_id UUID NOT NULL,
    action VARCHAR(30) NOT NULL,
    previous_status VARCHAR(20),
    new_status VARCHAR(20) NOT NULL,
    actor_id UUID NOT NULL,
    reason VARCHAR(1000),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_uuah_action CHECK (
        action IN ('ASSIGNED', 'ACTIVATED', 'SUSPENDED', 'REVOKED', 'SET_DEFAULT')
    )
);

CREATE INDEX IF NOT EXISTS idx_uuah_assignment
    ON user_university_assignment_history (assignment_id, occurred_at DESC, id);

-- 4. Granular Permissions, Tenant Roles & Role Assignments (V30)
CREATE TABLE IF NOT EXISTS tenant_permissions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(80) NOT NULL UNIQUE,
    name VARCHAR(150) NOT NULL,
    category VARCHAR(50) NOT NULL,
    scope_level VARCHAR(30) NOT NULL,
    description VARCHAR(500),
    is_sensitive BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_tp_scope_level CHECK (
        scope_level IN ('PLATFORM', 'MULTI_UNIVERSITY', 'UNIVERSITY', 'DEPARTMENT', 'EXAMINATION')
    )
);

CREATE TABLE IF NOT EXISTS tenant_roles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(80) NOT NULL,
    name VARCHAR(150) NOT NULL,
    description VARCHAR(500),
    scope_level VARCHAR(30) NOT NULL,
    university_id UUID REFERENCES universities(id) ON DELETE RESTRICT,
    is_system_role BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_tr_scope_level CHECK (
        scope_level IN ('PLATFORM', 'MULTI_UNIVERSITY', 'UNIVERSITY', 'DEPARTMENT', 'EXAMINATION')
    ),
    CONSTRAINT chk_tr_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_tr_system_global CHECK (NOT is_system_role OR university_id IS NULL),
    CONSTRAINT chk_tr_version CHECK (version >= 0)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_tr_system_code
    ON tenant_roles (upper(code)) WHERE university_id IS NULL;
CREATE UNIQUE INDEX IF NOT EXISTS uq_tr_university_code
    ON tenant_roles (university_id, upper(code)) WHERE university_id IS NOT NULL;

CREATE TABLE IF NOT EXISTS tenant_role_permissions (
    role_id UUID NOT NULL REFERENCES tenant_roles(id) ON DELETE CASCADE,
    permission_id UUID NOT NULL REFERENCES tenant_permissions(id) ON DELETE RESTRICT,
    granted_by UUID,
    granted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (role_id, permission_id)
);

CREATE TABLE IF NOT EXISTS user_university_role_assignments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    assignment_id UUID NOT NULL REFERENCES user_university_assignments(id) ON DELETE RESTRICT,
    user_id UUID NOT NULL,
    university_id UUID NOT NULL,
    organisation_id UUID NOT NULL,
    role_id UUID NOT NULL REFERENCES tenant_roles(id) ON DELETE RESTRICT,
    scope_type VARCHAR(30) NOT NULL DEFAULT 'UNIVERSITY',
    scope_ref_id UUID,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    assigned_by UUID NOT NULL,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    revoked_at TIMESTAMPTZ,
    revoked_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_uura_scope_type CHECK (
        scope_type IN ('PLATFORM', 'MULTI_UNIVERSITY', 'UNIVERSITY', 'DEPARTMENT', 'EXAMINATION')
    ),
    CONSTRAINT chk_uura_status CHECK (status IN ('ACTIVE', 'REVOKED'))
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_uura_active
    ON user_university_role_assignments (
        assignment_id, role_id, scope_type,
        COALESCE(scope_ref_id, '00000000-0000-0000-0000-000000000000'::uuid)
    ) WHERE status = 'ACTIVE';

CREATE TABLE IF NOT EXISTS user_university_role_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id UUID NOT NULL,
    university_id UUID NOT NULL,
    role_id UUID NOT NULL REFERENCES tenant_roles(id) ON DELETE RESTRICT,
    permission_id UUID REFERENCES tenant_permissions(id) ON DELETE RESTRICT,
    action VARCHAR(40) NOT NULL,
    scope_type VARCHAR(30),
    scope_ref_id UUID,
    actor_id UUID NOT NULL,
    notes VARCHAR(1000),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_uurh_action CHECK (
        action IN ('ROLE_ASSIGNED', 'ROLE_REVOKED', 'PERMISSION_GRANTED', 'PERMISSION_REVOKED', 'ROLE_CREATED', 'ROLE_UPDATED')
    )
);

-- 5. Append-only Tenant Security Audit Logs (V30)
CREATE TABLE IF NOT EXISTS tenant_security_audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    actor_id UUID NOT NULL,
    university_id UUID,
    organisation_id UUID,
    event_type VARCHAR(60) NOT NULL,
    resource_type VARCHAR(60),
    resource_id UUID,
    outcome VARCHAR(20) NOT NULL CHECK (outcome IN ('ALLOWED', 'DENIED', 'ERROR')),
    reason VARCHAR(500),
    correlation_id UUID,
    metadata_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 6. Approval Workflows & Append-only History (V28)
CREATE TABLE IF NOT EXISTS approval_workflows (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    entity_type VARCHAR(40) NOT NULL,
    entity_id UUID NOT NULL,
    current_stage VARCHAR(40) NOT NULL,
    status VARCHAR(25) NOT NULL DEFAULT 'PENDING',
    submitted_by UUID NOT NULL,
    submitted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    decided_by UUID,
    decided_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    CONSTRAINT chk_aw_entity_type CHECK (
        entity_type IN ('QUESTION', 'QUESTION_PAPER', 'EXAMINATION', 'ASSESSMENT_SCHEME', 'ENROLMENT', 'USER', 'DEPARTMENT', 'ROLE')
    ),
    CONSTRAINT chk_aw_stage CHECK (
        current_stage IN ('FACULTY_DRAFT', 'DEPARTMENT_REVIEW', 'EXAM_CONTROLLER_REVIEW', 'UNIVERSITY_ADMIN_APPROVAL', 'PUBLISHED', 'RETURNED')
    ),
    CONSTRAINT chk_aw_status CHECK (
        status IN ('PENDING', 'IN_REVIEW', 'APPROVED', 'REJECTED', 'RETURNED')
    )
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_aw_entity_active
    ON approval_workflows (organisation_id, entity_type, entity_id)
    WHERE status IN ('PENDING', 'IN_REVIEW');

CREATE TABLE IF NOT EXISTS approval_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    workflow_id UUID NOT NULL REFERENCES approval_workflows (id) ON DELETE RESTRICT,
    from_stage VARCHAR(40),
    to_stage VARCHAR(40) NOT NULL,
    action VARCHAR(30) NOT NULL,
    actor_id UUID NOT NULL,
    actor_role VARCHAR(40),
    remarks VARCHAR(2000),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_ah_action CHECK (
        action IN ('SUBMITTED', 'REVIEWED', 'APPROVED', 'REJECTED', 'RETURNED', 'PUBLISHED')
    )
);

-- 7. Canonical Role Master (V37)
CREATE TABLE IF NOT EXISTS roles (
    role_id BIGINT GENERATED BY DEFAULT AS IDENTITY PRIMARY KEY,
    role_code VARCHAR(50) NOT NULL UNIQUE,
    role_name VARCHAR(100) NOT NULL,
    description TEXT,
    role_type VARCHAR(30) NOT NULL,
    mapped_system_role VARCHAR(50),
    is_system_role BOOLEAN NOT NULL DEFAULT TRUE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP,
    CONSTRAINT chk_roles_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_roles_type CHECK (role_type IN ('ADMIN', 'ACADEMIC'))
);

-- 8. Seed canonical permissions
INSERT INTO tenant_permissions (code, name, category, scope_level, description, is_sensitive) VALUES
    ('PLATFORM_MANAGE', 'Manage Platform', 'PLATFORM', 'PLATFORM', 'Full SaaS platform configuration and administration', TRUE),
    ('TENANT_CREATE', 'Create Tenant', 'TENANT', 'PLATFORM', 'Register new university tenants', TRUE),
    ('TENANT_UPDATE', 'Update Tenant', 'TENANT', 'PLATFORM', 'Update tenant configuration, features, and subscriptions', TRUE),
    ('TENANT_SUSPEND', 'Suspend Tenant', 'TENANT', 'PLATFORM', 'Suspend, disable, or reactivate university tenants', TRUE),
    ('UNIVERSITY_VIEW', 'View University', 'UNIVERSITY', 'UNIVERSITY', 'View university profile and branding', FALSE),
    ('UNIVERSITY_MANAGE', 'Manage University', 'UNIVERSITY', 'UNIVERSITY', 'Update university profile, branding, and academic settings', FALSE),
    ('USER_CREATE', 'Create User Assignment', 'USER', 'UNIVERSITY', 'Assign users to a university', FALSE),
    ('USER_UPDATE', 'Update User Assignment', 'USER', 'UNIVERSITY', 'Activate or suspend user assignments', FALSE),
    ('USER_DISABLE', 'Disable User Assignment', 'USER', 'UNIVERSITY', 'Revoke user university memberships', TRUE),
    ('ROLE_CREATE', 'Create Custom Role', 'RBAC', 'UNIVERSITY', 'Create university-scoped custom roles', TRUE),
    ('ROLE_ASSIGN', 'Assign Role', 'RBAC', 'UNIVERSITY', 'Assign roles within delegated authority', TRUE),
    ('ROLE_REVOKE', 'Revoke Role', 'RBAC', 'UNIVERSITY', 'Revoke assigned roles', TRUE),
    ('DEPARTMENT_CREATE', 'Create Department', 'ACADEMIC', 'DEPARTMENT', 'Create academic departments', FALSE),
    ('DEPARTMENT_UPDATE', 'Update Department', 'ACADEMIC', 'DEPARTMENT', 'Update academic departments', FALSE),
    ('STUDENT_CREATE', 'Create Student', 'STUDENT', 'UNIVERSITY', 'Enrol students into the university', FALSE),
    ('STUDENT_UPDATE', 'Update Student', 'STUDENT', 'UNIVERSITY', 'Update student enrolments and progression', FALSE),
    ('STUDENT_VERIFY', 'Verify Student', 'STUDENT', 'UNIVERSITY', 'Verify student documents and eligibility', FALSE),
    ('EXAM_CREATE', 'Create Examination', 'EXAM', 'EXAMINATION', 'Create examinations and schedules', FALSE),
    ('EXAM_UPDATE', 'Update Examination', 'EXAM', 'EXAMINATION', 'Update draft examinations and configurations', FALSE),
    ('EXAM_APPROVE', 'Approve Examination', 'EXAM', 'EXAMINATION', 'Approve examinations for publication', FALSE),
    ('EXAM_PUBLISH', 'Publish Examination', 'EXAM', 'EXAMINATION', 'Publish approved examinations and results', TRUE),
    ('QUESTION_CREATE', 'Create Question', 'QUESTION_BANK', 'DEPARTMENT', 'Create and edit question bank items', FALSE),
    ('QUESTION_APPROVE', 'Approve Question', 'QUESTION_BANK', 'EXAMINATION', 'Approve question papers for examination use', FALSE),
    ('PROCTOR_ASSIGN', 'Assign Proctor', 'PROCTORING', 'EXAMINATION', 'Assign proctors to examinations', FALSE),
    ('MONITORING_VIEW', 'View Live Monitoring', 'PROCTORING', 'EXAMINATION', 'View live proctoring sessions and heartbeats', TRUE),
    ('INCIDENT_REVIEW', 'Review Incidents', 'PROCTORING', 'EXAMINATION', 'Review monitoring incidents and evidence', TRUE),
    ('REPORT_VIEW', 'View Reports', 'REPORTING', 'UNIVERSITY', 'View tenant-scoped operational and academic reports', FALSE),
    ('REPORT_EXPORT', 'Export Reports', 'REPORTING', 'UNIVERSITY', 'Export tenant-scoped reports', TRUE)
ON CONFLICT (code) DO NOTHING;

-- 9. Seed system tenant_roles (8 core + 4 mapped from V37)
INSERT INTO tenant_roles (code, name, description, scope_level, university_id, is_system_role) VALUES
    ('PLATFORM_SUPER_ADMIN', 'Platform Super Admin', 'Global SaaS platform administrator', 'PLATFORM', NULL, TRUE),
    ('MULTI_UNIVERSITY_ADMIN', 'Multi-University Admin', 'Delegated administrator across assigned universities', 'MULTI_UNIVERSITY', NULL, TRUE),
    ('UNIVERSITY_ADMIN', 'University Admin', 'Independent administrator for a single university tenant', 'UNIVERSITY', NULL, TRUE),
    ('DEPARTMENT_ADMIN', 'Department Admin', 'Administrator for a department within a university', 'DEPARTMENT', NULL, TRUE),
    ('EXAM_CONTROLLER', 'Exam Controller', 'Controller overseeing examinations, approvals, and publishing', 'UNIVERSITY', NULL, TRUE),
    ('EXAMINER', 'Examiner', 'Examiner creating questions, exams, and reviewing attempts', 'EXAMINATION', NULL, TRUE),
    ('PROCTOR', 'Proctor', 'Proctor monitoring assigned examinations and incidents', 'EXAMINATION', NULL, TRUE),
    ('STUDENT', 'Student', 'Candidate enrolled in a university taking examinations', 'EXAMINATION', NULL, TRUE),
    ('CONSULTANT', 'Consultant Admin', 'Manages consultant organization, team leaders and vendors.', 'DEPARTMENT', NULL, TRUE),
    ('TEAMLEADER', 'Team Leader', 'Manages assigned team members and applications.', 'DEPARTMENT', NULL, TRUE),
    ('VENDOR', 'Vendor / Executive', 'Creates student applications and uploads documents.', 'DEPARTMENT', NULL, TRUE),
    ('FACULTY', 'Faculty / Instructor', 'Manages assigned courses and student learning activities.', 'DEPARTMENT', NULL, TRUE)
ON CONFLICT DO NOTHING;

-- 10. Seed canonical 12 Role Master entries (V37)
INSERT INTO roles (role_id, role_code, role_name, description, role_type, mapped_system_role) VALUES
    (1, 'DEPT_SUPER_ADMIN', 'Department Super Admin', 'Overall system administrator with full system control.', 'ADMIN', 'PLATFORM_SUPER_ADMIN'),
    (2, 'CONSULTANT_ADMIN', 'Consultant Admin', 'Manages consultant organization, team leaders and vendors.', 'ADMIN', 'CONSULTANT'),
    (3, 'TEAM_LEADER', 'Team Leader', 'Manages assigned team members and applications.', 'ADMIN', 'TEAMLEADER'),
    (4, 'VENDOR_EXECUTIVE', 'Vendor / Executive', 'Creates student applications and uploads documents.', 'ADMIN', 'VENDOR'),
    (5, 'STUDENT', 'Student', 'Accesses enrolled courses, learning materials and examinations.', 'ACADEMIC', 'STUDENT'),
    (6, 'LMS_ADMIN', 'LMS Administrator', 'Manages LMS configuration, courses and learning operations.', 'ACADEMIC', 'UNIVERSITY_ADMIN'),
    (7, 'FACULTY', 'Faculty / Instructor', 'Manages assigned courses and student learning activities.', 'ACADEMIC', 'FACULTY'),
    (8, 'COURSE_COORDINATOR', 'Course Coordinator', 'Coordinates academic courses and activities.', 'ACADEMIC', 'DEPARTMENT_ADMIN'),
    (9, 'EXAM_COORDINATOR', 'Examination Coordinator', 'Manages examination scheduling and operations.', 'ACADEMIC', 'EXAM_CONTROLLER'),
    (10, 'EXAMINER', 'Examiner / Evaluator', 'Evaluates assigned examinations and submits marks.', 'ACADEMIC', 'EXAMINER'),
    (11, 'RESULT_CONTROLLER', 'Result Controller', 'Verifies examination data and processes results.', 'ACADEMIC', 'EXAM_CONTROLLER'),
    (12, 'RESULT_PUBLISHER', 'Result Publisher', 'Publishes approved examination results.', 'ACADEMIC', 'UNIVERSITY_ADMIN')
ON CONFLICT (role_code) DO NOTHING;

SELECT setval(
    pg_get_serial_sequence('role_management.roles', 'role_id'),
    COALESCE((SELECT MAX(role_id) FROM role_management.roles), 1),
    EXISTS (SELECT 1 FROM role_management.roles)
);

-- 11. Seed core role -> permission mappings
INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code = 'PLATFORM_SUPER_ADMIN' AND r.university_id IS NULL
  AND p.code IN (
      'PLATFORM_MANAGE', 'TENANT_CREATE', 'TENANT_UPDATE', 'TENANT_SUSPEND',
      'UNIVERSITY_VIEW', 'USER_CREATE', 'USER_UPDATE', 'USER_DISABLE',
      'ROLE_ASSIGN', 'ROLE_REVOKE', 'REPORT_VIEW', 'REPORT_EXPORT'
  )
ON CONFLICT DO NOTHING;

INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code = 'UNIVERSITY_ADMIN' AND r.university_id IS NULL
  AND p.code IN (
      'UNIVERSITY_VIEW', 'UNIVERSITY_MANAGE', 'USER_CREATE', 'USER_UPDATE', 'USER_DISABLE',
      'ROLE_CREATE', 'ROLE_ASSIGN', 'ROLE_REVOKE',
      'DEPARTMENT_CREATE', 'DEPARTMENT_UPDATE',
      'STUDENT_CREATE', 'STUDENT_UPDATE', 'STUDENT_VERIFY',
      'EXAM_CREATE', 'EXAM_UPDATE', 'EXAM_APPROVE', 'EXAM_PUBLISH',
      'QUESTION_CREATE', 'QUESTION_APPROVE',
      'PROCTOR_ASSIGN', 'MONITORING_VIEW', 'INCIDENT_REVIEW',
      'REPORT_VIEW', 'REPORT_EXPORT'
  )
ON CONFLICT DO NOTHING;

INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code = 'DEPARTMENT_ADMIN' AND r.university_id IS NULL
  AND p.code IN (
      'UNIVERSITY_VIEW', 'DEPARTMENT_UPDATE',
      'STUDENT_CREATE', 'STUDENT_UPDATE', 'STUDENT_VERIFY',
      'QUESTION_CREATE', 'EXAM_CREATE', 'EXAM_UPDATE', 'REPORT_VIEW'
  )
ON CONFLICT DO NOTHING;

INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code = 'EXAM_CONTROLLER' AND r.university_id IS NULL
  AND p.code IN (
      'UNIVERSITY_VIEW', 'EXAM_CREATE', 'EXAM_UPDATE', 'EXAM_APPROVE', 'EXAM_PUBLISH',
      'QUESTION_CREATE', 'QUESTION_APPROVE',
      'PROCTOR_ASSIGN', 'MONITORING_VIEW', 'INCIDENT_REVIEW',
      'REPORT_VIEW', 'REPORT_EXPORT'
  )
ON CONFLICT DO NOTHING;

INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code = 'EXAMINER' AND r.university_id IS NULL
  AND p.code IN ('UNIVERSITY_VIEW', 'QUESTION_CREATE', 'EXAM_CREATE', 'EXAM_UPDATE', 'REPORT_VIEW')
ON CONFLICT DO NOTHING;

INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code = 'PROCTOR' AND r.university_id IS NULL
  AND p.code IN ('UNIVERSITY_VIEW', 'MONITORING_VIEW', 'INCIDENT_REVIEW')
ON CONFLICT DO NOTHING;

INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code = 'STUDENT' AND r.university_id IS NULL
  AND p.code IN ('UNIVERSITY_VIEW')
ON CONFLICT DO NOTHING;
