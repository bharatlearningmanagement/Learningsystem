SET search_path TO role_management;

CREATE TABLE IF NOT EXISTS role_management.export_jobs (
    id              UUID PRIMARY KEY,
    university_id   UUID,
    organisation_id UUID,
    resource_key    VARCHAR(80)  NOT NULL,
    format          VARCHAR(16)  NOT NULL,
    scope           VARCHAR(32)  NOT NULL,
    status          VARCHAR(24)  NOT NULL,
    total_records   BIGINT       NOT NULL DEFAULT 0,
    file_name       VARCHAR(255),
    content_type    VARCHAR(120),
    size_bytes      BIGINT,
    object_key      VARCHAR(500),
    query_digest    VARCHAR(128) NOT NULL,
    requested_by    UUID         NOT NULL,
    requested_role  VARCHAR(60)  NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at    TIMESTAMPTZ,
    expires_at      TIMESTAMPTZ,
    error_message   TEXT
);

CREATE INDEX IF NOT EXISTS idx_rm_export_jobs_req
    ON role_management.export_jobs (requested_by, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_rm_export_jobs_uni
    ON role_management.export_jobs (university_id, created_at DESC);

CREATE TABLE IF NOT EXISTS role_management.export_audit_logs (
    id              UUID PRIMARY KEY,
    university_id   UUID,
    organisation_id UUID,
    actor_id        UUID         NOT NULL,
    actor_role      VARCHAR(60)  NOT NULL,
    job_id          UUID,
    resource_key    VARCHAR(80)  NOT NULL,
    format          VARCHAR(16)  NOT NULL,
    scope           VARCHAR(32)  NOT NULL,
    record_count    BIGINT       NOT NULL DEFAULT 0,
    columns_json    TEXT         NOT NULL,
    query_digest    VARCHAR(128) NOT NULL,
    outcome         VARCHAR(24)  NOT NULL,
    details         TEXT,
    occurred_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_rm_export_audit_uni
    ON role_management.export_audit_logs (university_id, occurred_at DESC);

CREATE INDEX IF NOT EXISTS idx_rm_up_uni_created
    ON role_management.user_profiles (organisation_id, university_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_rm_up_status
    ON role_management.user_profiles (university_id, activation_status, approval_status);
CREATE INDEX IF NOT EXISTS idx_rm_dept_created
    ON role_management.academic_departments (organisation_id, university_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_rm_roles_uni_created
    ON role_management.tenant_roles (university_id, scope_level, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_rm_uua_uni_assigned
    ON role_management.user_university_assignments (university_id, status, assigned_at DESC);
CREATE INDEX IF NOT EXISTS idx_rm_wf_org_submitted
    ON role_management.approval_workflows (organisation_id, status, submitted_at DESC);
