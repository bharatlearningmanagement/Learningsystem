-- ============================================================================
-- V35: Versioned Examination Consent & Legal Policy Management.
-- Zero SET search_path so Flyway honors any configured/test schema cleanly.
-- Preserves all historical policy versions and immutable consent records.
-- ============================================================================

CREATE TABLE IF NOT EXISTS exam_policies (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    university_id UUID,
    policy_code VARCHAR(80) NOT NULL,
    policy_version INT NOT NULL DEFAULT 1,
    policy_title VARCHAR(200) NOT NULL,
    policy_content TEXT NOT NULL,
    instructions_summary TEXT,
    monitoring_disclosure TEXT,
    privacy_notice TEXT,
    retention_notice TEXT,
    approval_status VARCHAR(30) NOT NULL DEFAULT 'APPROVED'
        CHECK (approval_status IN ('DRAFT', 'APPROVED', 'ARCHIVED')),
    effective_from TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    effective_to TIMESTAMPTZ,
    created_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_exam_policies_code_version
    ON exam_policies (
        organisation_id,
        COALESCE(university_id, '00000000-0000-0000-0000-000000000000'::uuid),
        policy_code,
        policy_version
    );

CREATE TABLE IF NOT EXISTS student_exam_consents (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    university_id UUID,
    student_id UUID NOT NULL,
    examination_id UUID NOT NULL,
    attempt_id UUID,
    policy_id UUID NOT NULL REFERENCES exam_policies(id) ON DELETE RESTRICT,
    policy_version INT NOT NULL,
    instructions_acknowledged BOOLEAN NOT NULL,
    integrity_acknowledged BOOLEAN NOT NULL,
    monitoring_acknowledged BOOLEAN NOT NULL,
    privacy_acknowledged BOOLEAN NOT NULL,
    optional_analytics_consent BOOLEAN NOT NULL DEFAULT FALSE,
    accepted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_mandatory_consents CHECK (
        instructions_acknowledged = TRUE
        AND integrity_acknowledged = TRUE
        AND monitoring_acknowledged = TRUE
        AND privacy_acknowledged = TRUE
    )
);

CREATE INDEX IF NOT EXISTS idx_student_exam_consents_lookup
    ON student_exam_consents (student_id, examination_id, policy_version);

-- Default baseline platform examination policy (idempotent)
INSERT INTO exam_policies (
    id, organisation_id, university_id, policy_code, policy_version,
    policy_title, policy_content, instructions_summary,
    monitoring_disclosure, privacy_notice, retention_notice,
    approval_status, created_by
) VALUES (
    '99000000-0000-4000-8000-000000000001'::uuid,
    '30000000-0000-4000-8000-000000000002'::uuid,
    NULL,
    'DEFAULT_EXAM_POLICY',
    1,
    'Standard University Examination Rules, Integrity & Privacy Policy',
    'By starting this examination you agree to abide by all university academic integrity, proctoring, and submission regulations. Unauthorised aids, screen-sharing termination, tab switching, and third-party assistance are strictly prohibited and may result in incident review or attempt termination.',
    'Read all questions carefully. Saved answers are preserved automatically. Submit before the timer expires; late entries follow the configured grace policy.',
    'Where enabled for this examination, webcam, microphone, screen sharing, room inspection, periodic screenshots, and activity events may be monitored and recorded for integrity review.',
    'Personal data, verification images, and monitoring recordings are processed solely for examination delivery, integrity verification, and authorised academic review in compliance with university data protection rules.',
    'Examination evidence and consent records are retained securely in private encrypted storage according to the university retention schedule and deleted automatically upon expiry.',
    'APPROVED',
    '30000000-0000-4000-8000-000000000001'::uuid
)
ON CONFLICT DO NOTHING;
