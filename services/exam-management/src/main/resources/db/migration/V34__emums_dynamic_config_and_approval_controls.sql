-- ============================================================================
-- V34: Dynamic EMUMS configuration management & scoped approval delegations.
-- Incremental & non-breaking: reuses existing universities & approval_workflows.
-- ============================================================================

SET search_path TO exam_management;

CREATE TABLE IF NOT EXISTS configuration_definitions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    config_key VARCHAR(120) NOT NULL UNIQUE,
    category VARCHAR(60) NOT NULL,
    data_type VARCHAR(30) NOT NULL CHECK (data_type IN ('BOOLEAN', 'STRING', 'INTEGER', 'DECIMAL', 'JSON')),
    default_value TEXT NOT NULL,
    description TEXT,
    security_locked BOOLEAN NOT NULL DEFAULT FALSE,
    allow_university_override BOOLEAN NOT NULL DEFAULT TRUE,
    allow_department_override BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS configuration_values (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    definition_id UUID NOT NULL REFERENCES configuration_definitions(id) ON DELETE CASCADE,
    organisation_id UUID NOT NULL,
    university_id UUID,
    department_id UUID,
    config_value TEXT NOT NULL,
    active_version INT NOT NULL DEFAULT 1,
    updated_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_config_values_scope
    ON configuration_values (
        definition_id,
        organisation_id,
        COALESCE(university_id, '00000000-0000-0000-0000-000000000000'::uuid),
        COALESCE(department_id, '00000000-0000-0000-0000-000000000000'::uuid)
    );

CREATE TABLE IF NOT EXISTS configuration_versions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    configuration_value_id UUID NOT NULL REFERENCES configuration_values(id) ON DELETE CASCADE,
    version_number INT NOT NULL,
    old_value TEXT,
    new_value TEXT NOT NULL,
    changed_by UUID NOT NULL,
    change_reason TEXT,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS approval_delegations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    university_id UUID NOT NULL,
    delegator_user_id UUID NOT NULL,
    delegate_user_id UUID NOT NULL,
    entity_type VARCHAR(60) NOT NULL,
    valid_from TIMESTAMPTZ NOT NULL,
    valid_to TIMESTAMPTZ NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'REVOKED', 'EXPIRED')),
    reason TEXT,
    created_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_delegation_not_self CHECK (delegator_user_id <> delegate_user_id),
    CONSTRAINT chk_delegation_window CHECK (valid_to > valid_from)
);

-- Seed core EMUMS configuration definitions (idempotent)
INSERT INTO configuration_definitions (
    config_key, category, data_type, default_value, description,
    security_locked, allow_university_override, allow_department_override
) VALUES
    ('emums.examination.approval-required', 'EXAMINATION', 'BOOLEAN', 'true', 'Require independent approval before publishing examinations', FALSE, TRUE, FALSE),
    ('emums.examination.self-approval-allowed', 'EXAMINATION', 'BOOLEAN', 'false', 'Security invariant: creator/submitter can never self-approve', TRUE, FALSE, FALSE),
    ('emums.examination.creation.require-blueprint', 'EXAMINATION', 'BOOLEAN', 'true', 'Require an approved blueprint before finalising question paper', FALSE, TRUE, FALSE),
    ('emums.examination.creation.require-question-paper-for-publication', 'EXAMINATION', 'BOOLEAN', 'true', 'Require an approved question paper prior to publishing', FALSE, TRUE, FALSE),
    ('emums.approval.self-approval-allowed', 'APPROVAL', 'BOOLEAN', 'false', 'Security invariant: self-approval is permanently disabled', TRUE, FALSE, FALSE),
    ('emums.approval.rejection-reason-required', 'APPROVAL', 'BOOLEAN', 'true', 'Require a written reason when rejecting or requesting changes', FALSE, TRUE, FALSE),
    ('emums.proctoring.room-inspection-enabled', 'PROCTORING', 'BOOLEAN', 'true', 'Require guided 360 room inspection prior to exam start', FALSE, TRUE, TRUE),
    ('emums.proctoring.admit-card-verification-enabled', 'PROCTORING', 'BOOLEAN', 'true', 'Require admit card verification prior to exam start', FALSE, TRUE, TRUE),
    ('emums.proctoring.screen-sharing-enabled', 'PROCTORING', 'BOOLEAN', 'true', 'Require continuous full-screen sharing during exams', FALSE, TRUE, TRUE),
    ('emums.proctoring.recording-enabled', 'PROCTORING', 'BOOLEAN', 'true', 'Record webcam and screen segments during monitored exams', FALSE, TRUE, FALSE)
ON CONFLICT (config_key) DO NOTHING;

CREATE INDEX IF NOT EXISTS idx_config_values_uni ON configuration_values (university_id);
CREATE INDEX IF NOT EXISTS idx_approval_delegations_delegate ON approval_delegations (delegate_user_id, status);
