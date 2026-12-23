-- Forward-only migration: Multi-Tenant SaaS Foundation, Hierarchical RBAC,
-- User-University Assignments, Subscriptions, and Tenant-Aware Indexes.
-- Existing migrations V1-V29 and all existing application data remain untouched.

-- =========================================================================
-- 1. EXTEND EXISTING UNIVERSITY MASTER & BRANDING (NO DUPLICATE TABLE)
-- =========================================================================

ALTER TABLE universities
    ADD COLUMN IF NOT EXISTS tenant_key VARCHAR(100),
    ADD COLUMN IF NOT EXISTS settings_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN IF NOT EXISTS feature_flags_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    ADD COLUMN IF NOT EXISTS activated_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS suspended_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS suspension_reason VARCHAR(1000);

-- Backfill stable tenant_key for existing universities without breaking uniqueness.
UPDATE universities
SET tenant_key = lower(regexp_replace(code, '[^a-zA-Z0-9]+', '-', 'g')) || '-' || left(id::text, 8)
WHERE tenant_key IS NULL;

UPDATE universities
SET activated_at = created_at
WHERE status = 'ACTIVE' AND activated_at IS NULL;

ALTER TABLE universities
    ALTER COLUMN tenant_key SET NOT NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_universities_tenant_key
    ON universities (lower(tenant_key));

ALTER TABLE universities
    DROP CONSTRAINT IF EXISTS chk_universities_status;

ALTER TABLE universities
    ADD CONSTRAINT chk_universities_status CHECK (
        status IN ('PENDING', 'ACTIVE', 'INACTIVE', 'SUSPENDED', 'DISABLED')
    );

ALTER TABLE universities
    DROP CONSTRAINT IF EXISTS chk_universities_tenant_key_not_blank;

ALTER TABLE universities
    ADD CONSTRAINT chk_universities_tenant_key_not_blank CHECK (btrim(tenant_key) <> '');

ALTER TABLE universities
    DROP CONSTRAINT IF EXISTS chk_universities_settings_object;

ALTER TABLE universities
    ADD CONSTRAINT chk_universities_settings_object CHECK (jsonb_typeof(settings_json) = 'object');

ALTER TABLE universities
    DROP CONSTRAINT IF EXISTS chk_universities_features_object;

ALTER TABLE universities
    ADD CONSTRAINT chk_universities_features_object CHECK (jsonb_typeof(feature_flags_json) = 'object');

-- Expand audit actions on existing university_audit_logs table.
ALTER TABLE university_audit_logs
    DROP CONSTRAINT IF EXISTS chk_university_audit_action;

ALTER TABLE university_audit_logs
    ADD CONSTRAINT chk_university_audit_action CHECK (
        action IN (
            'CREATED', 'TENANT_REGISTERED', 'UPDATED', 'ACTIVATED', 'DEACTIVATED',
            'SUSPENDED', 'DISABLED', 'SET_DEFAULT', 'BRANDING_UPDATED',
            'CONFIG_UPDATED', 'FEATURES_UPDATED', 'SUBSCRIPTION_ASSIGNED'
        )
    );

-- Extend existing university_branding table with exam instructions & notification templates.
ALTER TABLE university_branding
    ADD COLUMN IF NOT EXISTS examination_instructions TEXT,
    ADD COLUMN IF NOT EXISTS notification_templates_json JSONB NOT NULL DEFAULT '{}'::jsonb;

ALTER TABLE university_branding
    DROP CONSTRAINT IF EXISTS chk_university_branding_notifications_object;

ALTER TABLE university_branding
    ADD CONSTRAINT chk_university_branding_notifications_object
        CHECK (jsonb_typeof(notification_templates_json) = 'object');

-- =========================================================================
-- 2. GLOBAL USER <-> MULTI-UNIVERSITY ASSIGNMENTS
-- =========================================================================

CREATE TABLE user_university_assignments (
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

-- Prevent duplicate active or suspended memberships for the same user & university.
CREATE UNIQUE INDEX uq_uua_active_user_university
    ON user_university_assignments (user_id, university_id)
    WHERE status IN ('ACTIVE', 'SUSPENDED');

CREATE INDEX idx_uua_user_status
    ON user_university_assignments (user_id, status, university_id);

CREATE INDEX idx_uua_university_status
    ON user_university_assignments (university_id, status, user_id);

CREATE TRIGGER trg_uua_updated_at
    BEFORE UPDATE ON user_university_assignments
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE user_university_assignment_history (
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

CREATE INDEX idx_uuah_assignment
    ON user_university_assignment_history (assignment_id, occurred_at DESC, id);

CREATE INDEX idx_uuah_user_university
    ON user_university_assignment_history (user_id, university_id, occurred_at DESC);

CREATE TRIGGER trg_uuah_append_only
    BEFORE UPDATE OR DELETE ON user_university_assignment_history
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();

-- =========================================================================
-- 3. HIERARCHICAL ROLES, GRANULAR PERMISSIONS & SCOPED ASSIGNMENTS
-- =========================================================================

CREATE TABLE tenant_permissions (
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

CREATE TABLE tenant_roles (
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

CREATE UNIQUE INDEX uq_tr_system_code
    ON tenant_roles (upper(code))
    WHERE university_id IS NULL;

CREATE UNIQUE INDEX uq_tr_university_code
    ON tenant_roles (university_id, upper(code))
    WHERE university_id IS NOT NULL;

CREATE TRIGGER trg_tr_updated_at
    BEFORE UPDATE ON tenant_roles
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE tenant_role_permissions (
    role_id UUID NOT NULL REFERENCES tenant_roles(id) ON DELETE CASCADE,
    permission_id UUID NOT NULL REFERENCES tenant_permissions(id) ON DELETE RESTRICT,
    granted_by UUID,
    granted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (role_id, permission_id)
);

CREATE TABLE user_university_role_assignments (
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

CREATE UNIQUE INDEX uq_uura_active
    ON user_university_role_assignments (assignment_id, role_id, scope_type, COALESCE(scope_ref_id, '00000000-0000-0000-0000-000000000000'::uuid))
    WHERE status = 'ACTIVE';

CREATE INDEX idx_uura_user_university_status
    ON user_university_role_assignments (user_id, university_id, status);

CREATE TRIGGER trg_uura_updated_at
    BEFORE UPDATE ON user_university_role_assignments
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE user_university_role_history (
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

CREATE INDEX idx_uurh_university
    ON user_university_role_history (university_id, occurred_at DESC, id);

CREATE TRIGGER trg_uurh_append_only
    BEFORE UPDATE OR DELETE ON user_university_role_history
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();

-- Seed Granular Permissions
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

-- Seed 8 Default Hierarchical System Roles
INSERT INTO tenant_roles (code, name, description, scope_level, university_id, is_system_role) VALUES
    ('PLATFORM_SUPER_ADMIN', 'Platform Super Admin', 'Global SaaS platform administrator', 'PLATFORM', NULL, TRUE),
    ('MULTI_UNIVERSITY_ADMIN', 'Multi-University Admin', 'Delegated administrator across assigned universities', 'MULTI_UNIVERSITY', NULL, TRUE),
    ('UNIVERSITY_ADMIN', 'University Admin', 'Independent administrator for a single university tenant', 'UNIVERSITY', NULL, TRUE),
    ('DEPARTMENT_ADMIN', 'Department Admin', 'Administrator for a department within a university', 'DEPARTMENT', NULL, TRUE),
    ('EXAM_CONTROLLER', 'Exam Controller', 'Controller overseeing examinations, approvals, and publishing', 'UNIVERSITY', NULL, TRUE),
    ('EXAMINER', 'Examiner', 'Examiner creating questions, exams, and reviewing attempts', 'EXAMINATION', NULL, TRUE),
    ('PROCTOR', 'Proctor', 'Proctor monitoring assigned examinations and incidents', 'EXAMINATION', NULL, TRUE),
    ('STUDENT', 'Student', 'Candidate enrolled in a university taking examinations', 'EXAMINATION', NULL, TRUE)
ON CONFLICT DO NOTHING;

-- Explicit Role -> Permission Mappings (NO implicit unrestricted inheritance)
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
WHERE r.code = 'MULTI_UNIVERSITY_ADMIN' AND r.university_id IS NULL
  AND p.code IN (
      'UNIVERSITY_VIEW', 'UNIVERSITY_MANAGE', 'USER_CREATE', 'USER_UPDATE',
      'DEPARTMENT_CREATE', 'DEPARTMENT_UPDATE', 'STUDENT_CREATE', 'STUDENT_UPDATE', 'STUDENT_VERIFY',
      'EXAM_CREATE', 'EXAM_UPDATE', 'EXAM_APPROVE', 'REPORT_VIEW', 'REPORT_EXPORT'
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
  AND p.code IN (
      'UNIVERSITY_VIEW', 'QUESTION_CREATE', 'EXAM_CREATE', 'EXAM_UPDATE', 'REPORT_VIEW'
  )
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

-- =========================================================================
-- 4. SAAS SUBSCRIPTION PLANS & CONFIGURABLE ENTITLEMENTS
-- =========================================================================

CREATE TABLE subscription_plans (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code VARCHAR(40) NOT NULL UNIQUE,
    name VARCHAR(120) NOT NULL,
    description VARCHAR(500),
    max_students INTEGER NOT NULL DEFAULT 100 CHECK (max_students >= 1),
    max_admins INTEGER NOT NULL DEFAULT 5 CHECK (max_admins >= 1),
    max_exams INTEGER NOT NULL DEFAULT 25 CHECK (max_exams >= 1),
    max_concurrent_exams INTEGER NOT NULL DEFAULT 5 CHECK (max_concurrent_exams >= 1),
    storage_quota_gb INTEGER NOT NULL DEFAULT 10 CHECK (storage_quota_gb >= 1),
    video_recording_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    recording_retention_days INTEGER NOT NULL DEFAULT 30 CHECK (recording_retention_days >= 0),
    ai_proctoring_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    advanced_reporting_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'INACTIVE')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TRIGGER trg_subscription_plans_updated_at
    BEFORE UPDATE ON subscription_plans
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

INSERT INTO subscription_plans (
    code, name, description, max_students, max_admins, max_exams,
    max_concurrent_exams, storage_quota_gb, video_recording_enabled,
    recording_retention_days, ai_proctoring_enabled, advanced_reporting_enabled
) VALUES
    ('FREE_TRIAL', 'Free Trial', 'Evaluation plan for new universities', 100, 3, 10, 2, 5, FALSE, 7, FALSE, FALSE),
    ('BASIC', 'Basic', 'Core examination management for small institutions', 1000, 10, 100, 10, 50, FALSE, 30, FALSE, TRUE),
    ('PROFESSIONAL', 'Professional', 'Full proctoring, recording, and reporting', 10000, 50, 1000, 50, 500, TRUE, 90, TRUE, TRUE),
    ('ENTERPRISE', 'Enterprise', 'High-scale multi-campus SaaS deployment', 100000, 500, 10000, 500, 5000, TRUE, 365, TRUE, TRUE)
ON CONFLICT (code) DO NOTHING;

CREATE TABLE university_subscriptions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    university_id UUID NOT NULL UNIQUE REFERENCES universities(id) ON DELETE RESTRICT,
    organisation_id UUID NOT NULL,
    plan_id UUID NOT NULL REFERENCES subscription_plans(id) ON DELETE RESTRICT,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('TRIAL', 'ACTIVE', 'PAST_DUE', 'SUSPENDED', 'CANCELLED')),
    starts_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    ends_at TIMESTAMPTZ,
    entitlement_overrides_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    assigned_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    CONSTRAINT fk_uni_sub_university
        FOREIGN KEY (university_id, organisation_id)
        REFERENCES universities (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT chk_uni_sub_overrides_object CHECK (jsonb_typeof(entitlement_overrides_json) = 'object')
);

CREATE TRIGGER trg_university_subscriptions_updated_at
    BEFORE UPDATE ON university_subscriptions
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- Backfill existing universities with default BASIC subscription if none exists.
INSERT INTO university_subscriptions (university_id, organisation_id, plan_id, status, assigned_by)
SELECT u.id, u.organisation_id, p.id, 'ACTIVE', u.created_by
FROM universities u
JOIN subscription_plans p ON p.code = 'BASIC'
WHERE NOT EXISTS (
    SELECT 1 FROM university_subscriptions s WHERE s.university_id = u.id
);

-- =========================================================================
-- 5. APPEND-ONLY TENANT SECURITY AUDIT LOGS
-- =========================================================================

CREATE TABLE tenant_security_audit_logs (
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

CREATE INDEX idx_tsal_university_time
    ON tenant_security_audit_logs (university_id, occurred_at DESC, id);

CREATE INDEX idx_tsal_actor_time
    ON tenant_security_audit_logs (actor_id, occurred_at DESC, id);

CREATE TRIGGER trg_tsal_append_only
    BEFORE UPDATE OR DELETE ON tenant_security_audit_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();

-- =========================================================================
-- 6. SAFE TENANT IDENTIFIER BACKFILL ON EXISTING EXAM & PROCTORING TABLES
-- =========================================================================

-- Examinations
ALTER TABLE examinations
    ADD COLUMN IF NOT EXISTS university_id UUID REFERENCES universities(id) ON DELETE RESTRICT;

UPDATE examinations e
SET university_id = u.id
FROM universities u
WHERE e.university_id IS NULL
  AND u.organisation_id = e.organisation_id
  AND u.is_default = TRUE;

CREATE INDEX IF NOT EXISTS idx_examinations_university_status
    ON examinations (university_id, status, created_at DESC);

-- Student Enrollments (legacy V14 table)
ALTER TABLE student_enrollments
    ADD COLUMN IF NOT EXISTS university_id UUID REFERENCES universities(id) ON DELETE RESTRICT;

UPDATE student_enrollments se
SET university_id = u.id
FROM universities u
WHERE se.university_id IS NULL
  AND u.organisation_id = se.organisation_id
  AND u.is_default = TRUE;

CREATE INDEX IF NOT EXISTS idx_student_enrollments_university_status
    ON student_enrollments (university_id, status, created_at DESC);

-- Monitoring Sessions (backfill via exam_attempts -> examinations)
ALTER TABLE monitoring_sessions
    ADD COLUMN IF NOT EXISTS university_id UUID REFERENCES universities(id) ON DELETE RESTRICT;

UPDATE monitoring_sessions ms
SET university_id = e.university_id
FROM exam_attempts ea
JOIN examinations e ON e.id = ea.exam_id
WHERE ms.university_id IS NULL
  AND ms.attempt_id = ea.id
  AND e.university_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_monitoring_sessions_university
    ON monitoring_sessions (university_id, last_heartbeat_at DESC);

-- Monitoring Incidents (backfill via exam_attempts -> examinations)
ALTER TABLE monitoring_incidents
    ADD COLUMN IF NOT EXISTS university_id UUID REFERENCES universities(id) ON DELETE RESTRICT;

UPDATE monitoring_incidents mi
SET university_id = e.university_id
FROM exam_attempts ea
JOIN examinations e ON e.id = ea.exam_id
WHERE mi.university_id IS NULL
  AND mi.exam_attempt_id = ea.id
  AND e.university_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_monitoring_incidents_university_status
    ON monitoring_incidents (university_id, review_status, created_at DESC);

COMMENT ON TABLE user_university_assignments IS 'Global user memberships across one or more universities.';
COMMENT ON TABLE tenant_roles IS 'Hierarchical scoped roles (PLATFORM, MULTI_UNIVERSITY, UNIVERSITY, DEPARTMENT, EXAMINATION) plus university custom roles.';
COMMENT ON TABLE tenant_permissions IS 'Granular platform and tenant permissions mapped explicitly to roles.';
COMMENT ON TABLE subscription_plans IS 'Configurable SaaS subscription plans and feature entitlements.';
COMMENT ON TABLE university_subscriptions IS 'Active SaaS subscription assignment per university tenant.';
COMMENT ON TABLE tenant_security_audit_logs IS 'Append-only cross-tenant access and authorization audit trail.';
