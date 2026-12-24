-- V36: Separate ownership actors on examinations, approval comment columns, and workflow notifications

-- 1. Examinations: explicit server-side submitted_by / reviewed_by / approval_comment tracking
ALTER TABLE examinations
    ADD COLUMN IF NOT EXISTS submitted_by UUID,
    ADD COLUMN IF NOT EXISTS submitted_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS reviewed_by UUID,
    ADD COLUMN IF NOT EXISTS reviewed_at TIMESTAMPTZ,
    ADD COLUMN IF NOT EXISTS approval_comment VARCHAR(2000),
    ADD COLUMN IF NOT EXISTS return_reason VARCHAR(2000);

CREATE INDEX IF NOT EXISTS idx_examinations_submitted_by
    ON examinations (organisation_id, submitted_by)
    WHERE deleted_at IS NULL AND submitted_by IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_examinations_reviewed_by
    ON examinations (organisation_id, reviewed_by)
    WHERE deleted_at IS NULL AND reviewed_by IS NOT NULL;

-- 2. Question paper blueprints: approval comment persistence
ALTER TABLE question_paper_blueprints
    ADD COLUMN IF NOT EXISTS approval_comment VARCHAR(2000);

-- 3. Assessment schemes: approval comment persistence
ALTER TABLE assessment_schemes
    ADD COLUMN IF NOT EXISTS approval_comment VARCHAR(2000);

-- 4. Question bank versions: publish / approval comment persistence
ALTER TABLE question_bank_versions
    ADD COLUMN IF NOT EXISTS publish_comment VARCHAR(2000);

-- 5. Workflow notifications (configurable in-app / email delivery log)
CREATE TABLE IF NOT EXISTS workflow_notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    university_id UUID,
    recipient_user_id UUID,
    recipient_role VARCHAR(60),
    event_type VARCHAR(50) NOT NULL,
    entity_type VARCHAR(50) NOT NULL,
    entity_id UUID NOT NULL,
    entity_name VARCHAR(255),
    title VARCHAR(255) NOT NULL,
    message VARCHAR(2000) NOT NULL,
    channel VARCHAR(20) NOT NULL DEFAULT 'IN_APP',
    delivery_status VARCHAR(20) NOT NULL DEFAULT 'SENT',
    created_by_user_id UUID,
    submitted_by_user_id UUID,
    actor_user_id UUID NOT NULL,
    read_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_wn_channel CHECK (channel IN ('IN_APP', 'EMAIL', 'BOTH')),
    CONSTRAINT chk_wn_delivery CHECK (delivery_status IN ('PENDING', 'SENT', 'SKIPPED', 'FAILED'))
);

CREATE INDEX IF NOT EXISTS idx_wn_org_recipient_created
    ON workflow_notifications (organisation_id, recipient_user_id, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_wn_org_role_created
    ON workflow_notifications (organisation_id, recipient_role, created_at DESC);

CREATE INDEX IF NOT EXISTS idx_wn_entity
    ON workflow_notifications (organisation_id, entity_type, entity_id, created_at DESC);

COMMENT ON TABLE workflow_notifications IS 'Configurable in-app and email notifications for submit, approve, reject, and return-for-correction workflow events.';
