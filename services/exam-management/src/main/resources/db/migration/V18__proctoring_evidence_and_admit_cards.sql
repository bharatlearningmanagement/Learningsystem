-- Shared evidence subsystem used by all proctoring submodules (admit cards, room
-- inspection, screenshots, recordings, incident evidence, supervisor uploads).
CREATE TABLE proctoring_evidence (
    id UUID PRIMARY KEY,
    organisation_id UUID NOT NULL,
    evidence_type VARCHAR(40) NOT NULL CHECK (evidence_type IN (
        'ADMIT_CARD', 'ROOM_INSPECTION_VIDEO', 'WEBCAM_SCREENSHOT', 'SCREEN_SHARE_SCREENSHOT',
        'EXAM_RECORDING', 'INCIDENT_VIDEO_SEGMENT', 'SUPERVISOR_UPLOAD')),
    exam_id UUID REFERENCES examinations(id) ON DELETE RESTRICT,
    exam_attempt_id UUID REFERENCES exam_attempts(id) ON DELETE RESTRICT,
    candidate_id UUID,
    uploaded_by UUID NOT NULL,
    storage_key VARCHAR(255) NOT NULL UNIQUE,
    content_type VARCHAR(100) NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    size_bytes BIGINT NOT NULL CHECK (size_bytes > 0),
    sha256_hash VARCHAR(64) NOT NULL CHECK (sha256_hash ~ '^[0-9a-f]{64}$'),
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'DELETED')),
    retention_expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    deleted_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0)
);

CREATE INDEX idx_proctoring_evidence_exam ON proctoring_evidence (exam_id, created_at DESC);
CREATE INDEX idx_proctoring_evidence_attempt ON proctoring_evidence (exam_attempt_id, created_at DESC);
CREATE INDEX idx_proctoring_evidence_candidate ON proctoring_evidence (candidate_id, created_at DESC);
CREATE INDEX idx_proctoring_evidence_retention ON proctoring_evidence (status, retention_expires_at)
    WHERE status = 'ACTIVE';

-- Original evidence content/identity columns can never change after upload; only
-- lifecycle columns (status, retention_expires_at, deleted_at, version) may change.
CREATE FUNCTION prevent_evidence_content_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF OLD.storage_key IS DISTINCT FROM NEW.storage_key
        OR OLD.sha256_hash IS DISTINCT FROM NEW.sha256_hash
        OR OLD.content_type IS DISTINCT FROM NEW.content_type
        OR OLD.original_filename IS DISTINCT FROM NEW.original_filename
        OR OLD.size_bytes IS DISTINCT FROM NEW.size_bytes
        OR OLD.evidence_type IS DISTINCT FROM NEW.evidence_type
        OR OLD.exam_id IS DISTINCT FROM NEW.exam_id
        OR OLD.exam_attempt_id IS DISTINCT FROM NEW.exam_attempt_id
        OR OLD.candidate_id IS DISTINCT FROM NEW.candidate_id
        OR OLD.organisation_id IS DISTINCT FROM NEW.organisation_id
        OR OLD.uploaded_by IS DISTINCT FROM NEW.uploaded_by
        OR OLD.created_at IS DISTINCT FROM NEW.created_at THEN
        RAISE EXCEPTION 'Evidence content is immutable' USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_proctoring_evidence_immutable
    BEFORE UPDATE ON proctoring_evidence
    FOR EACH ROW EXECUTE FUNCTION prevent_evidence_content_mutation();
CREATE TRIGGER trg_proctoring_evidence_no_delete
    BEFORE DELETE ON proctoring_evidence
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();

-- Append-only access/lifecycle audit trail for all evidence.
CREATE TABLE proctoring_audit_logs (
    id UUID PRIMARY KEY,
    organisation_id UUID NOT NULL,
    evidence_id UUID REFERENCES proctoring_evidence(id) ON DELETE RESTRICT,
    actor_id UUID NOT NULL,
    action VARCHAR(30) NOT NULL CHECK (action IN
        ('UPLOADED', 'ACCESS_GRANTED', 'ACCESS_DENIED', 'RETENTION_APPLIED', 'DELETED')),
    metadata JSONB,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);

CREATE INDEX idx_proctoring_audit_evidence ON proctoring_audit_logs (evidence_id, occurred_at);
CREATE INDEX idx_proctoring_audit_actor ON proctoring_audit_logs (actor_id, occurred_at DESC);
CREATE TRIGGER trg_proctoring_audit_append_only
    BEFORE UPDATE OR DELETE ON proctoring_audit_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();

-- Admit card verification submodule.
CREATE TABLE exam_admit_cards (
    id UUID PRIMARY KEY,
    exam_id UUID NOT NULL REFERENCES examinations(id) ON DELETE RESTRICT,
    candidate_id UUID NOT NULL,
    evidence_id UUID NOT NULL REFERENCES proctoring_evidence(id) ON DELETE RESTRICT,
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING_REVIEW', 'APPROVED', 'REJECTED')),
    declared_name VARCHAR(255),
    declared_enrolment_number VARCHAR(100),
    extraction_status VARCHAR(20) NOT NULL DEFAULT 'UNAVAILABLE'
        CHECK (extraction_status IN ('UNAVAILABLE', 'EXTRACTED', 'FAILED')),
    reviewed_by UUID,
    reviewed_at TIMESTAMPTZ,
    review_notes VARCHAR(2000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    UNIQUE (exam_id, candidate_id)
);

CREATE INDEX idx_exam_admit_cards_status ON exam_admit_cards (exam_id, status);
CREATE INDEX idx_exam_admit_cards_candidate ON exam_admit_cards (candidate_id);

CREATE TABLE admit_card_verifications (
    id UUID PRIMARY KEY,
    admit_card_id UUID NOT NULL REFERENCES exam_admit_cards(id) ON DELETE RESTRICT,
    actor_id UUID NOT NULL,
    action VARCHAR(20) NOT NULL CHECK (action IN ('SUBMITTED', 'RESUBMITTED', 'APPROVED', 'REJECTED')),
    previous_status VARCHAR(20),
    new_status VARCHAR(20) NOT NULL,
    notes VARCHAR(2000),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);

CREATE INDEX idx_admit_card_verifications ON admit_card_verifications (admit_card_id, occurred_at);
CREATE TRIGGER trg_admit_card_verifications_append_only
    BEFORE UPDATE OR DELETE ON admit_card_verifications
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();
