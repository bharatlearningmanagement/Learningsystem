CREATE TABLE approval_workflows (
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
        entity_type IN ('QUESTION', 'QUESTION_PAPER', 'EXAMINATION', 'ASSESSMENT_SCHEME', 'ENROLMENT')
    ),
    CONSTRAINT chk_aw_stage CHECK (
        current_stage IN ('FACULTY_DRAFT', 'DEPARTMENT_REVIEW', 'EXAM_CONTROLLER_REVIEW', 'UNIVERSITY_ADMIN_APPROVAL', 'PUBLISHED', 'RETURNED')
    ),
    CONSTRAINT chk_aw_status CHECK (
        status IN ('PENDING', 'IN_REVIEW', 'APPROVED', 'REJECTED', 'RETURNED')
    )
);

CREATE UNIQUE INDEX uq_aw_entity_active
    ON approval_workflows (organisation_id, entity_type, entity_id)
    WHERE status IN ('PENDING', 'IN_REVIEW');

CREATE INDEX idx_aw_org_stage_status
    ON approval_workflows (organisation_id, entity_type, current_stage, status, submitted_at);

CREATE TRIGGER trg_approval_workflows_updated_at
    BEFORE UPDATE ON approval_workflows
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE approval_history (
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

CREATE INDEX idx_approval_history_workflow
    ON approval_history (organisation_id, workflow_id, occurred_at DESC, id);

CREATE TRIGGER trg_approval_history_append_only
    BEFORE UPDATE OR DELETE ON approval_history
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();

COMMENT ON TABLE approval_workflows IS 'Reusable multi-stage approval workflow tracking for questions, papers, exams, and assessment schemes.';
COMMENT ON TABLE approval_history IS 'Append-only transition history for multi-stage approval workflows.';
