-- Unified Search, Filter, Date Range, Saved Filter Presets, Export Jobs & Performance Indexes (EMUMS)

CREATE TABLE IF NOT EXISTS saved_filter_presets (
    id                UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    owner_user_id     UUID         NOT NULL,
    organisation_id   UUID         NOT NULL,
    university_id     UUID,
    module_key        VARCHAR(60)  NOT NULL,
    page_key          VARCHAR(80)  NOT NULL,
    resource_key      VARCHAR(80)  NOT NULL,
    preset_name       VARCHAR(120) NOT NULL,
    query_json        JSONB        NOT NULL,
    is_default        BOOLEAN      NOT NULL DEFAULT FALSE,
    is_shared         BOOLEAN      NOT NULL DEFAULT FALSE,
    shared_with_roles JSONB        NOT NULL DEFAULT '[]'::jsonb,
    created_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version           BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT chk_sfp_name_not_blank CHECK (btrim(preset_name) <> ''),
    CONSTRAINT chk_sfp_query_object CHECK (jsonb_typeof(query_json) = 'object')
);

CREATE INDEX IF NOT EXISTS idx_sfp_owner_page
    ON saved_filter_presets (owner_user_id, organisation_id, page_key, updated_at DESC);
CREATE INDEX IF NOT EXISTS idx_sfp_shared_page
    ON saved_filter_presets (organisation_id, page_key, is_shared)
    WHERE is_shared = TRUE;
CREATE UNIQUE INDEX IF NOT EXISTS uq_sfp_owner_default
    ON saved_filter_presets (
        owner_user_id,
        COALESCE(university_id, '00000000-0000-0000-0000-000000000000'::uuid),
        page_key
    )
    WHERE is_default = TRUE;

CREATE TABLE IF NOT EXISTS export_jobs (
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
    storage_key     VARCHAR(500),
    query_digest    VARCHAR(128) NOT NULL,
    requested_by    UUID         NOT NULL,
    requested_role  VARCHAR(60)  NOT NULL,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at    TIMESTAMPTZ,
    expires_at      TIMESTAMPTZ,
    error_message   TEXT
);

CREATE INDEX IF NOT EXISTS idx_exam_export_jobs_req
    ON export_jobs (requested_by, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_exam_export_jobs_uni
    ON export_jobs (university_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_exam_export_jobs_exp
    ON export_jobs (status, expires_at) WHERE status = 'COMPLETED';

CREATE TABLE IF NOT EXISTS export_audit_logs (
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

CREATE INDEX IF NOT EXISTS idx_exam_export_audit_uni
    ON export_audit_logs (university_id, occurred_at DESC);

-- Composite B-tree indexes supporting Unified Search, Field Filtering, Date Range, and Sorting
CREATE INDEX IF NOT EXISTS idx_exams_uni_status_created
    ON examinations (organisation_id, university_id, status, created_at DESC)
    WHERE deleted_at IS NULL;
CREATE INDEX IF NOT EXISTS idx_exams_uni_published
    ON examinations (university_id, published_at DESC)
    WHERE deleted_at IS NULL AND published_at IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_student_enrol_uni_status_created
    ON student_enrolments (organisation_id, university_id, enrolment_status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_qb_versions_status_type_created
    ON question_bank_versions (status, question_type, difficulty, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_blueprints_uni_status_created
    ON question_paper_blueprints (organisation_id, university_id, status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_assess_schemes_org_status_created
    ON assessment_schemes (organisation_id, status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_approvals_org_status_submitted
    ON approval_workflows (organisation_id, status, submitted_at DESC);
CREATE INDEX IF NOT EXISTS idx_incidents_uni_status_created
    ON monitoring_incidents (university_id, review_status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_mon_sessions_uni_hb
    ON monitoring_sessions (university_id, last_heartbeat_at DESC);
CREATE INDEX IF NOT EXISTS idx_assignments_exam_status_at
    ON exam_assignments (exam_id, assignment_status, assigned_at DESC);
CREATE INDEX IF NOT EXISTS idx_attempts_exam_status_sub
    ON exam_attempts (exam_id, status, submitted_at DESC);
