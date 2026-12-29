CREATE SCHEMA IF NOT EXISTS admission_management;

CREATE TABLE IF NOT EXISTS admission_management.admission_workflow_definition (
    id              UUID PRIMARY KEY,
    code            VARCHAR(60)  NOT NULL,
    version_number  INTEGER      NOT NULL,
    name            VARCHAR(150) NOT NULL,
    max_step        INTEGER      NOT NULL DEFAULT 7,
    active          BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_adm_wf_def_code_ver UNIQUE (code, version_number)
);

CREATE TABLE IF NOT EXISTS admission_management.admission_application (
    id                      UUID PRIMARY KEY,
    university_id           UUID         NOT NULL,
    department_id           UUID,
    degree_id               UUID,
    programme_id            UUID         NOT NULL,
    specialisation_id       UUID,
    academic_session_id     UUID         NOT NULL,
    application_ref         VARCHAR(64)  NOT NULL,
    enrollment_number       VARCHAR(64),
    consultant_id           UUID,
    team_leader_id          UUID,
    vendor_id               UUID         NOT NULL,
    current_step            INTEGER      NOT NULL DEFAULT 1,
    status                  VARCHAR(40)  NOT NULL DEFAULT 'DRAFT',
    workflow_version        INTEGER      NOT NULL DEFAULT 1,
    locked_for_fee_payment  BOOLEAN      NOT NULL DEFAULT FALSE,
    submitted_at            TIMESTAMPTZ,
    verified_at             TIMESTAMPTZ,
    verified_by             UUID,
    rejection_reason        TEXT,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by              UUID         NOT NULL,
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by              UUID         NOT NULL,
    version                 BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT uq_adm_app_ref UNIQUE (university_id, application_ref),
    CONSTRAINT uq_adm_app_enrollment UNIQUE (university_id, enrollment_number),
    CONSTRAINT chk_adm_app_step CHECK (current_step BETWEEN 1 AND 7),
    CONSTRAINT chk_adm_app_status CHECK (status IN (
        'DRAFT',
        'SUBMITTED_TO_TL',
        'CORRECTION_REQUESTED',
        'FORWARDED_TO_CONSULTANT',
        'FORWARDED_TO_DEPARTMENT',
        'DEPT_APPROVED_LOCKED_FOR_FEE',
        'DEPT_REJECTED'
    ))
);

CREATE INDEX IF NOT EXISTS idx_adm_app_uni_status ON admission_management.admission_application (university_id, status);
CREATE INDEX IF NOT EXISTS idx_adm_app_vendor ON admission_management.admission_application (university_id, vendor_id);
CREATE INDEX IF NOT EXISTS idx_adm_app_tl ON admission_management.admission_application (university_id, team_leader_id);
CREATE INDEX IF NOT EXISTS idx_adm_app_consultant ON admission_management.admission_application (university_id, consultant_id);
CREATE INDEX IF NOT EXISTS idx_adm_app_dept ON admission_management.admission_application (university_id, department_id);

CREATE TABLE IF NOT EXISTS admission_management.admission_applicant (
    id                      UUID PRIMARY KEY,
    application_id          UUID         NOT NULL UNIQUE REFERENCES admission_management.admission_application(id) ON DELETE CASCADE,
    university_id           UUID         NOT NULL,
    full_name               VARCHAR(160) NOT NULL,
    date_of_birth           DATE,
    gender                  VARCHAR(30),
    email                   VARCHAR(180) NOT NULL,
    phone                   VARCHAR(30)  NOT NULL,
    address_line            TEXT,
    city                    VARCHAR(100),
    state                   VARCHAR(100),
    postal_code             VARCHAR(20),
    highest_qualification   VARCHAR(120),
    previous_institution    VARCHAR(180),
    previous_percentage     NUMERIC(5,2),
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version                 BIGINT       NOT NULL DEFAULT 0
);

CREATE TABLE IF NOT EXISTS admission_management.admission_document (
    id                  UUID PRIMARY KEY,
    application_id      UUID         NOT NULL REFERENCES admission_management.admission_application(id) ON DELETE CASCADE,
    university_id       UUID         NOT NULL,
    document_type       VARCHAR(60)  NOT NULL,
    file_name           VARCHAR(255) NOT NULL,
    content_type        VARCHAR(120) NOT NULL,
    size_bytes          BIGINT       NOT NULL,
    object_key          VARCHAR(500) NOT NULL,
    verified            BOOLEAN      NOT NULL DEFAULT FALSE,
    verified_by         UUID,
    verified_at         TIMESTAMPTZ,
    uploaded_by         UUID         NOT NULL,
    uploaded_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_adm_doc_size CHECK (size_bytes > 0)
);
CREATE INDEX IF NOT EXISTS idx_adm_doc_app ON admission_management.admission_document (application_id);

CREATE TABLE IF NOT EXISTS admission_management.admission_verification (
    id                  UUID PRIMARY KEY,
    application_id      UUID         NOT NULL REFERENCES admission_management.admission_application(id) ON DELETE CASCADE,
    university_id       UUID         NOT NULL,
    step_number         INTEGER      NOT NULL,
    verifier_role       VARCHAR(40)  NOT NULL,
    verifier_id         UUID         NOT NULL,
    decision            VARCHAR(40)  NOT NULL,
    comments            TEXT,
    decided_at          TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_adm_ver_step CHECK (step_number IN (5, 6, 7))
);
CREATE INDEX IF NOT EXISTS idx_adm_ver_app ON admission_management.admission_verification (application_id, decided_at DESC);

CREATE TABLE IF NOT EXISTS admission_management.admission_approval_history (
    id                  UUID PRIMARY KEY,
    application_id      UUID         NOT NULL REFERENCES admission_management.admission_application(id) ON DELETE CASCADE,
    university_id       UUID         NOT NULL,
    from_step           INTEGER      NOT NULL,
    to_step             INTEGER      NOT NULL,
    from_status         VARCHAR(40)  NOT NULL,
    to_status           VARCHAR(40)  NOT NULL,
    action              VARCHAR(60)  NOT NULL,
    actor_id            UUID         NOT NULL,
    actor_role          VARCHAR(40)  NOT NULL,
    comments            TEXT,
    occurred_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_adm_hist_app ON admission_management.admission_approval_history (application_id, occurred_at ASC);

CREATE TABLE IF NOT EXISTS admission_management.admission_audit_event (
    id                  UUID PRIMARY KEY,
    application_id      UUID,
    university_id       UUID         NOT NULL,
    actor_id            UUID         NOT NULL,
    actor_role          VARCHAR(40)  NOT NULL,
    event_type          VARCHAR(80)  NOT NULL,
    previous_state      VARCHAR(40),
    new_state           VARCHAR(40),
    correlation_id      VARCHAR(80),
    details             TEXT,
    occurred_at         TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_adm_audit_uni ON admission_management.admission_audit_event (university_id, occurred_at DESC);

INSERT INTO admission_management.admission_workflow_definition (id, code, version_number, name, max_step, active)
VALUES ('a0000000-0000-4000-8000-000000000001', 'IIMT_CDOE_ADMISSION', 1, 'IIMT-CDOE Admission Workflow (Steps 1-7)', 7, TRUE)
ON CONFLICT (code, version_number) DO NOTHING;
