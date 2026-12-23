-- Forward-only migration completing the proctoring modular monolith schema.
-- Existing migrations V1-V28 remain untouched.

-- 1. Per-exam configurable proctoring policy (all flags default FALSE so existing
--    published examinations continue to work without breaking active flows).
CREATE TABLE exam_proctoring_policies (
    exam_id UUID PRIMARY KEY REFERENCES examinations(id) ON DELETE RESTRICT,
    organisation_id UUID NOT NULL,
    admit_card_required BOOLEAN NOT NULL DEFAULT FALSE,
    room_inspection_required BOOLEAN NOT NULL DEFAULT FALSE,
    identity_verification_required BOOLEAN NOT NULL DEFAULT FALSE,
    webcam_required BOOLEAN NOT NULL DEFAULT FALSE,
    microphone_required BOOLEAN NOT NULL DEFAULT FALSE,
    screen_share_required BOOLEAN NOT NULL DEFAULT FALSE,
    recording_required BOOLEAN NOT NULL DEFAULT FALSE,
    audio_recording_enabled BOOLEAN NOT NULL DEFAULT FALSE,
    instructions_ack_required BOOLEAN NOT NULL DEFAULT FALSE,
    monitoring_notice_required BOOLEAN NOT NULL DEFAULT FALSE,
    device_check_validity_minutes INTEGER NOT NULL DEFAULT 30 CHECK (device_check_validity_minutes BETWEEN 1 AND 1440),
    alert_cooldown_seconds INTEGER NOT NULL DEFAULT 60 CHECK (alert_cooldown_seconds BETWEEN 0 AND 3600),
    retention_days INTEGER NOT NULL DEFAULT 90 CHECK (retention_days BETWEEN 1 AND 3650),
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0)
);

CREATE INDEX idx_exam_proctoring_policies_org ON exam_proctoring_policies (organisation_id);

-- 2. Guided 360-degree room inspection submodule.
CREATE TABLE room_inspections (
    id UUID PRIMARY KEY,
    organisation_id UUID NOT NULL,
    exam_id UUID NOT NULL REFERENCES examinations(id) ON DELETE RESTRICT,
    candidate_id UUID NOT NULL,
    evidence_id UUID REFERENCES proctoring_evidence(id) ON DELETE RESTRICT,
    status VARCHAR(30) NOT NULL CHECK (status IN (
        'NOT_STARTED', 'IN_PROGRESS', 'PENDING_REVIEW', 'APPROVED', 'REJECTED', 'REINSPECTION_REQUIRED')),
    guidance_steps_completed JSONB NOT NULL DEFAULT '[]'::jsonb,
    candidate_notes VARCHAR(2000),
    reviewed_by UUID,
    reviewed_at TIMESTAMPTZ,
    review_notes VARCHAR(2000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    UNIQUE (exam_id, candidate_id)
);

CREATE INDEX idx_room_inspections_exam_status ON room_inspections (exam_id, status);
CREATE INDEX idx_room_inspections_candidate ON room_inspections (candidate_id);

CREATE TABLE room_inspection_history (
    id UUID PRIMARY KEY,
    inspection_id UUID NOT NULL REFERENCES room_inspections(id) ON DELETE RESTRICT,
    actor_id UUID NOT NULL,
    action VARCHAR(30) NOT NULL CHECK (action IN (
        'STARTED', 'SUBMITTED', 'RESUBMITTED', 'APPROVED', 'REJECTED', 'REINSPECTION_REQUIRED')),
    previous_status VARCHAR(30),
    new_status VARCHAR(30) NOT NULL,
    notes VARCHAR(2000),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);

CREATE INDEX idx_room_inspection_history ON room_inspection_history (inspection_id, occurred_at, id);
CREATE TRIGGER trg_room_inspection_history_append_only
    BEFORE UPDATE OR DELETE ON room_inspection_history
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();

-- 3. Pre-exam device & readiness checks.
CREATE TABLE pre_exam_device_checks (
    id UUID PRIMARY KEY,
    organisation_id UUID NOT NULL,
    exam_id UUID NOT NULL REFERENCES examinations(id) ON DELETE RESTRICT,
    candidate_id UUID NOT NULL,
    webcam_available BOOLEAN NOT NULL DEFAULT FALSE,
    microphone_available BOOLEAN NOT NULL DEFAULT FALSE,
    network_connected BOOLEAN NOT NULL DEFAULT FALSE,
    monitoring_connected BOOLEAN NOT NULL DEFAULT FALSE,
    recording_capable BOOLEAN NOT NULL DEFAULT FALSE,
    instructions_acknowledged BOOLEAN NOT NULL DEFAULT FALSE,
    monitoring_notice_acknowledged BOOLEAN NOT NULL DEFAULT FALSE,
    permissions_granted BOOLEAN NOT NULL DEFAULT FALSE,
    identity_verified BOOLEAN NOT NULL DEFAULT FALSE,
    alternative_verification_approved BOOLEAN NOT NULL DEFAULT FALSE,
    alternative_verification_notes VARCHAR(2000),
    status VARCHAR(30) NOT NULL CHECK (status IN (
        'NOT_STARTED', 'IN_PROGRESS', 'PENDING_REVIEW', 'VERIFIED', 'FAILED', 'EXPIRED')),
    details JSONB NOT NULL DEFAULT '{}'::jsonb,
    checked_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX idx_pre_exam_checks_lookup
    ON pre_exam_device_checks (exam_id, candidate_id, checked_at DESC);

-- 4. Monitoring session lifecycle events.
CREATE TABLE monitoring_events (
    id UUID PRIMARY KEY,
    organisation_id UUID NOT NULL,
    session_id UUID NOT NULL REFERENCES monitoring_sessions(id) ON DELETE RESTRICT,
    attempt_id UUID NOT NULL REFERENCES exam_attempts(id) ON DELETE RESTRICT,
    event_type VARCHAR(50) NOT NULL CHECK (event_type IN (
        'SESSION_INITIALIZED', 'SESSION_STARTED', 'SESSION_RECONNECTED',
        'SESSION_INTERRUPTED', 'SESSION_STOPPED', 'SESSION_EXPIRED',
        'CAMERA_CONNECTED', 'CAMERA_DISCONNECTED', 'MONITORING_ALERT')),
    severity VARCHAR(20) NOT NULL DEFAULT 'INFO' CHECK (severity IN ('INFO', 'WARNING', 'CRITICAL')),
    description VARCHAR(2000),
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);

CREATE INDEX idx_monitoring_events_session ON monitoring_events (session_id, occurred_at DESC);
CREATE INDEX idx_monitoring_events_attempt ON monitoring_events (attempt_id, occurred_at DESC);
CREATE TRIGGER trg_monitoring_events_append_only
    BEFORE UPDATE OR DELETE ON monitoring_events
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();

-- 5. AI-assisted activity detection observations (unverified alerts for human review).
CREATE TABLE activity_detection_results (
    id UUID PRIMARY KEY,
    organisation_id UUID NOT NULL,
    session_id UUID NOT NULL REFERENCES monitoring_sessions(id) ON DELETE RESTRICT,
    attempt_id UUID NOT NULL REFERENCES exam_attempts(id) ON DELETE RESTRICT,
    event_type VARCHAR(40) NOT NULL CHECK (event_type IN (
        'MULTIPLE_PERSONS_VISIBLE', 'CANDIDATE_OUT_OF_FRAME', 'CAMERA_OBSTRUCTED',
        'CAMERA_DISCONNECTED', 'POSSIBLE_PHONE_VISIBLE', 'TAB_HIDDEN',
        'FULLSCREEN_EXITED', 'MONITORING_INTERRUPTED')),
    provider_name VARCHAR(100) NOT NULL,
    confidence NUMERIC(5,4) CHECK (confidence IS NULL OR (confidence >= 0 AND confidence <= 1)),
    threshold_applied NUMERIC(5,4) CHECK (threshold_applied IS NULL OR (threshold_applied >= 0 AND threshold_applied <= 1)),
    forwarded_to_incident BOOLEAN NOT NULL DEFAULT FALSE,
    incident_id UUID REFERENCES monitoring_incidents(id) ON DELETE RESTRICT,
    metadata JSONB NOT NULL DEFAULT '{}'::jsonb,
    detected_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);

CREATE INDEX idx_activity_detection_session_type
    ON activity_detection_results (session_id, event_type, detected_at DESC);
CREATE INDEX idx_activity_detection_attempt
    ON activity_detection_results (attempt_id, detected_at DESC);

-- 6. Screenshot management metadata (binaries live in shared proctoring_evidence).
CREATE TABLE monitoring_screenshots (
    id UUID PRIMARY KEY,
    organisation_id UUID NOT NULL,
    exam_id UUID NOT NULL REFERENCES examinations(id) ON DELETE RESTRICT,
    exam_attempt_id UUID REFERENCES exam_attempts(id) ON DELETE RESTRICT,
    session_id UUID REFERENCES monitoring_sessions(id) ON DELETE RESTRICT,
    candidate_id UUID NOT NULL,
    evidence_id UUID NOT NULL REFERENCES proctoring_evidence(id) ON DELETE RESTRICT,
    source VARCHAR(30) NOT NULL CHECK (source IN ('WEBCAM', 'SCREEN_SHARE', 'SUPERVISOR_UPLOAD')),
    candidate_description VARCHAR(2000),
    event_description VARCHAR(2000),
    captured_by UUID NOT NULL,
    captured_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);

CREATE INDEX idx_monitoring_screenshots_attempt ON monitoring_screenshots (exam_attempt_id, captured_at DESC);
CREATE INDEX idx_monitoring_screenshots_exam ON monitoring_screenshots (exam_id, captured_at DESC);

-- 7. Video recording management and chunk tracking (binaries live in shared proctoring_evidence).
CREATE TABLE monitoring_recordings (
    id UUID PRIMARY KEY,
    organisation_id UUID NOT NULL,
    exam_id UUID NOT NULL REFERENCES examinations(id) ON DELETE RESTRICT,
    exam_attempt_id UUID NOT NULL REFERENCES exam_attempts(id) ON DELETE RESTRICT,
    session_id UUID REFERENCES monitoring_sessions(id) ON DELETE RESTRICT,
    candidate_id UUID NOT NULL,
    recording_type VARCHAR(30) NOT NULL CHECK (recording_type IN ('WEBCAM', 'WEBCAM_AUDIO', 'SCREEN_SHARE')),
    status VARCHAR(30) NOT NULL CHECK (status IN (
        'INITIALIZED', 'RECORDING', 'UPLOADING', 'FINALIZED', 'INCOMPLETE', 'FAILED')),
    expected_chunks INTEGER CHECK (expected_chunks IS NULL OR expected_chunks >= 0),
    received_chunks INTEGER NOT NULL DEFAULT 0 CHECK (received_chunks >= 0),
    total_size_bytes BIGINT NOT NULL DEFAULT 0 CHECK (total_size_bytes >= 0),
    retention_expires_at TIMESTAMPTZ,
    started_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    ended_at TIMESTAMPTZ,
    finalized_at TIMESTAMPTZ,
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0)
);

CREATE INDEX idx_monitoring_recordings_attempt ON monitoring_recordings (exam_attempt_id, started_at DESC);
CREATE INDEX idx_monitoring_recordings_status ON monitoring_recordings (status);

CREATE TABLE monitoring_recording_chunks (
    id UUID PRIMARY KEY,
    recording_id UUID NOT NULL REFERENCES monitoring_recordings(id) ON DELETE RESTRICT,
    chunk_sequence INTEGER NOT NULL CHECK (chunk_sequence >= 0),
    evidence_id UUID NOT NULL REFERENCES proctoring_evidence(id) ON DELETE RESTRICT,
    size_bytes BIGINT NOT NULL CHECK (size_bytes > 0),
    sha256_hash VARCHAR(64) NOT NULL CHECK (sha256_hash ~ '^[0-9a-f]{64}$'),
    duration_ms INTEGER CHECK (duration_ms IS NULL OR duration_ms >= 0),
    uploaded_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    UNIQUE (recording_id, chunk_sequence)
);

CREATE INDEX idx_monitoring_recording_chunks_rec ON monitoring_recording_chunks (recording_id, chunk_sequence);

-- 8. Expand monitoring_incidents to support alerts, manual reports and confirmed policy violations.
ALTER TABLE monitoring_incidents DROP CONSTRAINT IF EXISTS monitoring_incidents_incident_type_check;
ALTER TABLE monitoring_incidents ADD CONSTRAINT monitoring_incidents_incident_type_check
    CHECK (incident_type IN (
        'CANDIDATE_TECHNICAL_ISSUE', 'MONITORING_ALERT', 'ACTIVITY_DETECTION_ALERT', 'MANUAL_REPORT'));

ALTER TABLE monitoring_incidents DROP CONSTRAINT IF EXISTS monitoring_incidents_review_status_check;
ALTER TABLE monitoring_incidents ADD CONSTRAINT monitoring_incidents_review_status_check
    CHECK (review_status IN (
        'OPEN', 'UNDER_REVIEW', 'NEEDS_MORE_INFORMATION', 'DISMISSED',
        'CONFIRMED_POLICY_VIOLATION', 'RESOLVED'));

ALTER TABLE monitoring_incident_history DROP CONSTRAINT IF EXISTS monitoring_incident_history_action_check;
ALTER TABLE monitoring_incident_history ADD CONSTRAINT monitoring_incident_history_action_check
    CHECK (action IN (
        'CREATED', 'UNDER_REVIEW', 'NEEDS_MORE_INFORMATION', 'ESCALATED',
        'DISMISSED', 'CONFIRMED_POLICY_VIOLATION', 'RESOLVED', 'APPEAL_SUBMITTED'));

-- 9. Incident evidence associations.
CREATE TABLE monitoring_incident_evidence (
    id UUID PRIMARY KEY,
    incident_id UUID NOT NULL REFERENCES monitoring_incidents(id) ON DELETE RESTRICT,
    evidence_id UUID NOT NULL REFERENCES proctoring_evidence(id) ON DELETE RESTRICT,
    recording_id UUID REFERENCES monitoring_recordings(id) ON DELETE RESTRICT,
    segment_start_ms INTEGER CHECK (segment_start_ms IS NULL OR segment_start_ms >= 0),
    segment_end_ms INTEGER CHECK (segment_end_ms IS NULL OR segment_end_ms >= 0),
    caption VARCHAR(1000),
    linked_by UUID NOT NULL,
    linked_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    UNIQUE (incident_id, evidence_id)
);

CREATE INDEX idx_incident_evidence_incident ON monitoring_incident_evidence (incident_id, linked_at);

-- 10. Structured incident review decisions referencing institutional policy.
CREATE TABLE monitoring_incident_reviews (
    id UUID PRIMARY KEY,
    incident_id UUID NOT NULL REFERENCES monitoring_incidents(id) ON DELETE RESTRICT,
    reviewer_id UUID NOT NULL,
    decision VARCHAR(30) NOT NULL CHECK (decision IN (
        'UNDER_REVIEW', 'NEEDS_MORE_INFORMATION', 'ESCALATED',
        'DISMISSED', 'CONFIRMED_POLICY_VIOLATION', 'RESOLVED')),
    policy_reference VARCHAR(500),
    evidence_summary VARCHAR(2000),
    rationale VARCHAR(2000) NOT NULL CHECK (btrim(rationale) <> ''),
    decided_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);

CREATE INDEX idx_incident_reviews_incident ON monitoring_incident_reviews (incident_id, decided_at);
CREATE TRIGGER trg_incident_reviews_append_only
    BEFORE UPDATE OR DELETE ON monitoring_incident_reviews
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();

-- 11. Candidate appeals against confirmed or reviewed incidents.
CREATE TABLE monitoring_incident_appeals (
    id UUID PRIMARY KEY,
    incident_id UUID NOT NULL REFERENCES monitoring_incidents(id) ON DELETE RESTRICT,
    candidate_id UUID NOT NULL,
    statement VARCHAR(2000) NOT NULL CHECK (btrim(statement) <> ''),
    status VARCHAR(20) NOT NULL DEFAULT 'SUBMITTED' CHECK (status IN ('SUBMITTED', 'UNDER_REVIEW', 'UPHELD', 'REJECTED')),
    decided_by UUID,
    decision_notes VARCHAR(2000),
    submitted_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    decided_at TIMESTAMPTZ
);

CREATE INDEX idx_incident_appeals_incident ON monitoring_incident_appeals (incident_id, submitted_at DESC);
