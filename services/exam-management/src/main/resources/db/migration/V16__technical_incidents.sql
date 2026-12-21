CREATE TABLE monitoring_incidents (
    id UUID PRIMARY KEY,
    exam_attempt_id UUID NOT NULL REFERENCES exam_attempts(id) ON DELETE RESTRICT,
    incident_type VARCHAR(40) NOT NULL CHECK (incident_type = 'CANDIDATE_TECHNICAL_ISSUE'),
    description VARCHAR(2000) NOT NULL CHECK (btrim(description) <> ''),
    reported_by UUID NOT NULL,
    review_status VARCHAR(30) NOT NULL CHECK (review_status IN
        ('OPEN', 'UNDER_REVIEW', 'NEEDS_MORE_INFORMATION', 'DISMISSED', 'RESOLVED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0)
);

CREATE INDEX idx_monitoring_incidents_attempt ON monitoring_incidents (exam_attempt_id, created_at DESC);
CREATE INDEX idx_monitoring_incidents_status ON monitoring_incidents (review_status, created_at DESC);

CREATE TABLE monitoring_incident_history (
    id UUID PRIMARY KEY,
    incident_id UUID NOT NULL REFERENCES monitoring_incidents(id) ON DELETE RESTRICT,
    actor_id UUID NOT NULL,
    action VARCHAR(30) NOT NULL CHECK (action IN
        ('CREATED', 'UNDER_REVIEW', 'NEEDS_MORE_INFORMATION', 'DISMISSED', 'RESOLVED')),
    previous_status VARCHAR(30),
    new_status VARCHAR(30) NOT NULL,
    notes VARCHAR(2000),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_monitoring_incident_history ON monitoring_incident_history (incident_id, occurred_at, id);
CREATE TRIGGER trg_monitoring_incident_history_append_only
    BEFORE UPDATE OR DELETE ON monitoring_incident_history
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();
