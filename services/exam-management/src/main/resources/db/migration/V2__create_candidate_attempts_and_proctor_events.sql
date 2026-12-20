CREATE TABLE exam_attempts (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    assignment_id UUID NOT NULL REFERENCES exam_assignments(id) ON DELETE RESTRICT,
    exam_id UUID NOT NULL REFERENCES examinations(id) ON DELETE RESTRICT,
    candidate_id UUID NOT NULL,
    attempt_number INTEGER NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS',
    grading_status VARCHAR(20) NOT NULL DEFAULT 'NOT_STARTED',
    answers JSONB NOT NULL DEFAULT '{}'::JSONB,
    score NUMERIC(10, 2),
    maximum_score NUMERIC(10, 2) NOT NULL,
    started_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deadline_at TIMESTAMPTZ NOT NULL,
    submitted_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_exam_attempt_number UNIQUE (assignment_id, attempt_number),
    CONSTRAINT chk_exam_attempt_number CHECK (attempt_number > 0),
    CONSTRAINT chk_exam_attempt_status CHECK (status IN ('IN_PROGRESS', 'SUBMITTED', 'EXPIRED')),
    CONSTRAINT chk_exam_attempt_grading_status CHECK (
        grading_status IN ('NOT_STARTED', 'PENDING', 'COMPLETE')
    ),
    CONSTRAINT chk_exam_attempt_answers_object CHECK (jsonb_typeof(answers) = 'object'),
    CONSTRAINT chk_exam_attempt_maximum_score CHECK (maximum_score >= 0),
    CONSTRAINT chk_exam_attempt_score CHECK (
        score IS NULL OR (score >= 0 AND score <= maximum_score)
    ),
    CONSTRAINT chk_exam_attempt_submission_state CHECK (
        (status = 'IN_PROGRESS' AND submitted_at IS NULL AND grading_status = 'NOT_STARTED')
        OR (status = 'EXPIRED' AND submitted_at IS NULL)
        OR (status = 'SUBMITTED' AND submitted_at IS NOT NULL AND grading_status IN ('PENDING', 'COMPLETE'))
    ),
    CONSTRAINT chk_exam_attempt_deadline CHECK (deadline_at > started_at)
);

CREATE INDEX idx_exam_attempts_candidate_status
    ON exam_attempts (candidate_id, status, started_at DESC);
CREATE INDEX idx_exam_attempts_assignment_number
    ON exam_attempts (assignment_id, attempt_number DESC);

CREATE TABLE exam_proctor_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    attempt_id UUID NOT NULL REFERENCES exam_attempts(id) ON DELETE RESTRICT,
    event_type VARCHAR(40) NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL,
    received_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    metadata JSONB NOT NULL DEFAULT '{}'::JSONB,
    CONSTRAINT chk_exam_proctor_event_type CHECK (
        event_type IN ('TAB_CHANGED', 'FOCUS_LOST', 'WEBCAM_UNAVAILABLE', 'SCREEN_SHARE_STOPPED')
    ),
    CONSTRAINT chk_exam_proctor_event_metadata_object CHECK (jsonb_typeof(metadata) = 'object')
);

CREATE INDEX idx_exam_proctor_events_attempt_time
    ON exam_proctor_events (attempt_id, occurred_at);
