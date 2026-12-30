CREATE TABLE IF NOT EXISTS admission_management.export_jobs (
    id              UUID PRIMARY KEY,
    university_id   UUID,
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

CREATE INDEX IF NOT EXISTS idx_adm_export_jobs_req
    ON admission_management.export_jobs (requested_by, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_adm_export_jobs_uni
    ON admission_management.export_jobs (university_id, created_at DESC);

CREATE TABLE IF NOT EXISTS admission_management.export_audit_logs (
    id              UUID PRIMARY KEY,
    university_id   UUID,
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

CREATE INDEX IF NOT EXISTS idx_adm_export_audit_uni
    ON admission_management.export_audit_logs (university_id, occurred_at DESC);

CREATE INDEX IF NOT EXISTS idx_adm_app_uni_created
    ON admission_management.admission_application (university_id, created_at DESC, id DESC);
CREATE INDEX IF NOT EXISTS idx_adm_app_uni_submitted
    ON admission_management.admission_application (university_id, submitted_at DESC);
CREATE INDEX IF NOT EXISTS idx_adm_app_uni_verified
    ON admission_management.admission_application (university_id, verified_at DESC);
CREATE INDEX IF NOT EXISTS idx_adm_app_uni_programme
    ON admission_management.admission_application (university_id, programme_id);
CREATE INDEX IF NOT EXISTS idx_adm_applicant_app_email
    ON admission_management.admission_applicant (application_id, LOWER(email));
CREATE INDEX IF NOT EXISTS idx_adm_applicant_app_name
    ON admission_management.admission_applicant (application_id, LOWER(full_name));
