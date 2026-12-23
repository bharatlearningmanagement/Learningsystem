CREATE TABLE exam_timeframes (
    exam_id UUID PRIMARY KEY REFERENCES examinations (id) ON DELETE RESTRICT,
    organisation_id UUID NOT NULL,
    registration_start_at TIMESTAMPTZ,
    registration_end_at TIMESTAMPTZ,
    entry_open_at TIMESTAMPTZ NOT NULL,
    scheduled_start_at TIMESTAMPTZ NOT NULL,
    scheduled_end_at TIMESTAMPTZ NOT NULL,
    late_entry_cutoff_at TIMESTAMPTZ,
    duration_minutes INTEGER NOT NULL CHECK (duration_minutes > 0),
    submission_deadline_at TIMESTAMPTZ NOT NULL,
    timezone VARCHAR(80) NOT NULL DEFAULT 'UTC',
    updated_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    CONSTRAINT chk_et_registration_window CHECK (
        registration_start_at IS NULL OR registration_end_at IS NULL OR registration_end_at > registration_start_at
    ),
    CONSTRAINT chk_et_schedule_window CHECK (scheduled_end_at > scheduled_start_at),
    CONSTRAINT chk_et_entry_open CHECK (entry_open_at <= scheduled_start_at),
    CONSTRAINT chk_et_late_entry CHECK (
        late_entry_cutoff_at IS NULL OR (late_entry_cutoff_at >= scheduled_start_at AND late_entry_cutoff_at <= scheduled_end_at)
    ),
    CONSTRAINT chk_et_submission_deadline CHECK (submission_deadline_at >= scheduled_end_at),
    CONSTRAINT chk_et_timezone_not_blank CHECK (btrim(timezone) <> '')
);

CREATE TRIGGER trg_exam_timeframes_updated_at
    BEFORE UPDATE ON exam_timeframes
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE exam_extra_time_grants (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    exam_id UUID NOT NULL REFERENCES examinations (id) ON DELETE RESTRICT,
    candidate_id UUID NOT NULL,
    extra_minutes INTEGER NOT NULL CHECK (extra_minutes BETWEEN 1 AND 360),
    reason VARCHAR(1000) NOT NULL CHECK (btrim(reason) <> ''),
    approved_by UUID NOT NULL,
    approved_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_exam_extra_time_candidate UNIQUE (organisation_id, exam_id, candidate_id)
);

CREATE INDEX idx_exam_extra_time_exam
    ON exam_extra_time_grants (organisation_id, exam_id, candidate_id);

COMMENT ON TABLE exam_timeframes IS 'Authoritative server-side examination timeframe windows enforced by backend services.';
COMMENT ON TABLE exam_extra_time_grants IS 'Approved extra examination duration granted to individual candidates with reason and approver audit.';
