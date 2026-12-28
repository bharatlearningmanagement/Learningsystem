-- =========================================================================
-- V3: Create University User tables in role_management schema (role_db)
-- Stores NO passwords or credential hashes — credentials remain exclusively
-- owned by auth-service.
-- =========================================================================

SET search_path TO role_management;

CREATE TABLE IF NOT EXISTS user_profiles (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    auth_user_id UUID UNIQUE,
    organisation_id UUID NOT NULL,
    university_id UUID NOT NULL,
    username VARCHAR(100) NOT NULL,
    login_method VARCHAR(20) NOT NULL DEFAULT 'LOCAL',
    first_name VARCHAR(100) NOT NULL,
    middle_name VARCHAR(100),
    last_name VARCHAR(100) NOT NULL,
    display_name VARCHAR(250) NOT NULL,
    official_email VARCHAR(200) NOT NULL,
    mobile_number VARCHAR(30),
    preferred_language VARCHAR(20) DEFAULT 'en',
    employee_id VARCHAR(60),
    designation VARCHAR(120),
    user_type VARCHAR(30) NOT NULL DEFAULT 'ADMINISTRATIVE',
    membership_type VARCHAR(20) NOT NULL DEFAULT 'PERMANENT',
    membership_start_date DATE,
    membership_end_date DATE,
    is_primary_university BOOLEAN NOT NULL DEFAULT TRUE,
    account_expiry_date DATE,
    role_effective_date DATE,
    role_expiry_date DATE,
    primary_department_id UUID,
    primary_role_id UUID,
    assigned_department_ids JSONB NOT NULL DEFAULT '[]'::jsonb,
    assigned_role_ids JSONB NOT NULL DEFAULT '[]'::jsonb,
    role_scope VARCHAR(30) NOT NULL DEFAULT 'UNIVERSITY',
    request_comments VARCHAR(2000),
    approval_status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    activation_status VARCHAR(30) NOT NULL DEFAULT 'PENDING',
    credential_provisioning_status VARCHAR(30) NOT NULL DEFAULT 'NOT_STARTED',
    created_by UUID NOT NULL,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT chk_up_login_method CHECK (login_method IN ('LOCAL', 'SSO')),
    CONSTRAINT chk_up_user_type CHECK (user_type IN ('ADMINISTRATIVE', 'ACADEMIC', 'EXAMINATION', 'OTHER')),
    CONSTRAINT chk_up_membership_type CHECK (membership_type IN ('PERMANENT', 'TEMPORARY')),
    CONSTRAINT chk_up_role_scope CHECK (role_scope IN ('PLATFORM', 'MULTI_UNIVERSITY', 'UNIVERSITY', 'DEPARTMENT', 'EXAMINATION')),
    CONSTRAINT chk_up_approval_status CHECK (approval_status IN ('DRAFT', 'PENDING_APPROVAL', 'APPROVED', 'REJECTED')),
    CONSTRAINT chk_up_activation_status CHECK (activation_status IN ('PENDING', 'ACTIVE', 'INACTIVE', 'SUSPENDED')),
    CONSTRAINT chk_up_cred_status CHECK (credential_provisioning_status IN ('NOT_STARTED', 'PENDING', 'PROVISIONED', 'FAILED')),
    CONSTRAINT chk_up_membership_dates CHECK (membership_end_date IS NULL OR membership_start_date IS NULL OR membership_end_date > membership_start_date),
    CONSTRAINT chk_up_role_dates CHECK (role_expiry_date IS NULL OR role_effective_date IS NULL OR role_expiry_date > role_effective_date),
    CONSTRAINT chk_up_version CHECK (version >= 0)
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_user_profiles_username
    ON user_profiles (lower(username));

CREATE UNIQUE INDEX IF NOT EXISTS uq_user_profiles_uni_email
    ON user_profiles (university_id, lower(official_email));

CREATE UNIQUE INDEX IF NOT EXISTS uq_user_profiles_uni_emp_id
    ON user_profiles (university_id, lower(employee_id))
    WHERE employee_id IS NOT NULL AND btrim(employee_id) <> '';

CREATE INDEX IF NOT EXISTS idx_user_profiles_uni_status
    ON user_profiles (university_id, approval_status, activation_status);

CREATE TABLE IF NOT EXISTS user_department_memberships (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_profile_id UUID NOT NULL REFERENCES user_profiles(id) ON DELETE CASCADE,
    university_id UUID NOT NULL,
    department_id UUID NOT NULL REFERENCES academic_departments(id) ON DELETE RESTRICT,
    is_primary BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    assigned_by UUID NOT NULL,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_udm_status CHECK (status IN ('PENDING', 'ACTIVE', 'REVOKED')),
    CONSTRAINT uq_udm_profile_dept UNIQUE (user_profile_id, department_id)
);

CREATE TABLE IF NOT EXISTS user_profile_audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_profile_id UUID NOT NULL REFERENCES user_profiles(id) ON DELETE CASCADE,
    actor_id UUID NOT NULL,
    action VARCHAR(40) NOT NULL,
    details VARCHAR(1000),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
