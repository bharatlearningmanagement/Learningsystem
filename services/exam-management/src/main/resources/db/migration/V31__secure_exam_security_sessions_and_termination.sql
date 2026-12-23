-- Forward-only migration: Complete Secure Examination Session State Machine,
-- Screen-Share Tracking, Idempotent Termination Records, and Security Audit Logs.
-- Reuses existing examinations, exam_attempts, universities, and proctoring tables (V1-V30).

CREATE TABLE IF NOT EXISTS exam_security_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    university_id UUID REFERENCES universities(id) ON DELETE RESTRICT,
    exam_id UUID NOT NULL REFERENCES examinations(id) ON DELETE RESTRICT,
    attempt_id UUID REFERENCES exam_attempts(id) ON DELETE RESTRICT,
    student_id UUID NOT NULL,
    status VARCHAR(30) NOT NULL DEFAULT 'SECURITY_VERIFICATION' CHECK (status IN (
        'NOT_STARTED', 'SECURITY_VERIFICATION', 'READY', 'IN_PROGRESS',
        'LOCKED', 'UNDER_REVIEW', 'SUBMITTED', 'TERMINATED', 'COMPLETED'
    )),
    auth_verified BOOLEAN NOT NULL DEFAULT TRUE,
    eligibility_verified BOOLEAN NOT NULL DEFAULT FALSE,
    schedule_verified BOOLEAN NOT NULL DEFAULT FALSE,
    admit_card_verified BOOLEAN NOT NULL DEFAULT FALSE,
    webcam_verified BOOLEAN NOT NULL DEFAULT FALSE,
    microphone_verified BOOLEAN NOT NULL DEFAULT FALSE,
    room_inspection_verified BOOLEAN NOT NULL DEFAULT FALSE,
    screen_share_verified BOOLEAN NOT NULL DEFAULT FALSE,
    monitoring_ready BOOLEAN NOT NULL DEFAULT FALSE,
    screen_share_active BOOLEAN NOT NULL DEFAULT FALSE,
    warning_count INTEGER NOT NULL DEFAULT 0 CHECK (warning_count >= 0),
    violation_count INTEGER NOT NULL DEFAULT 0 CHECK (violation_count >= 0),
    locked_reason VARCHAR(1000),
    locked_at TIMESTAMPTZ,
    verified_at TIMESTAMPTZ,
    started_at TIMESTAMPTZ,
    ended_at TIMESTAMPTZ,
    created_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    CONSTRAINT uq_exam_security_sessions_exam_student UNIQUE (organisation_id, exam_id, student_id)
);

CREATE INDEX IF NOT EXISTS idx_ess_attempt ON exam_security_sessions (attempt_id);
CREATE INDEX IF NOT EXISTS idx_ess_university_status ON exam_security_sessions (university_id, status, updated_at DESC);

CREATE TRIGGER trg_exam_security_sessions_updated_at
    BEFORE UPDATE ON exam_security_sessions
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE IF NOT EXISTS exam_screen_share_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    security_session_id UUID NOT NULL REFERENCES exam_security_sessions(id) ON DELETE RESTRICT,
    exam_id UUID NOT NULL REFERENCES examinations(id) ON DELETE RESTRICT,
    attempt_id UUID REFERENCES exam_attempts(id) ON DELETE RESTRICT,
    student_id UUID NOT NULL,
    display_surface VARCHAR(40) NOT NULL DEFAULT 'monitor',
    status VARCHAR(30) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN (
        'ACTIVE', 'STOPPED', 'INTERRUPTED', 'SOURCE_CHANGED', 'CLOSED'
    )),
    started_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    ended_at TIMESTAMPTZ,
    ended_reason VARCHAR(1000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0)
);

CREATE INDEX IF NOT EXISTS idx_esss_security_session ON exam_screen_share_sessions (security_session_id, started_at DESC);

CREATE TRIGGER trg_exam_screen_share_sessions_updated_at
    BEFORE UPDATE ON exam_screen_share_sessions
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE IF NOT EXISTS exam_termination_records (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    university_id UUID REFERENCES universities(id) ON DELETE RESTRICT,
    exam_id UUID NOT NULL REFERENCES examinations(id) ON DELETE RESTRICT,
    attempt_id UUID NOT NULL UNIQUE REFERENCES exam_attempts(id) ON DELETE RESTRICT,
    security_session_id UUID REFERENCES exam_security_sessions(id) ON DELETE RESTRICT,
    student_id UUID NOT NULL,
    trigger_type VARCHAR(40) NOT NULL CHECK (trigger_type IN (
        'CRITICAL_VIOLATION', 'VIOLATION_LIMIT_EXCEEDED', 'PROCTOR_TERMINATION',
        'TIME_EXPIRED', 'ADMIN_TERMINATION'
    )),
    reason VARCHAR(2000) NOT NULL CHECK (btrim(reason) <> ''),
    answers_preserved_count INTEGER NOT NULL DEFAULT 0 CHECK (answers_preserved_count >= 0),
    terminated_by UUID NOT NULL,
    terminated_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    appeal_status VARCHAR(30) NOT NULL DEFAULT 'NONE' CHECK (appeal_status IN (
        'NONE', 'PENDING', 'UNDER_REVIEW', 'UPHELD', 'OVERTURNED'
    )),
    appeal_notes VARCHAR(2000),
    reviewed_by UUID,
    reviewed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0)
);

CREATE INDEX IF NOT EXISTS idx_etr_exam_student ON exam_termination_records (exam_id, student_id, terminated_at DESC);

CREATE TRIGGER trg_exam_termination_records_updated_at
    BEFORE UPDATE ON exam_termination_records
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE IF NOT EXISTS exam_security_audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    university_id UUID,
    exam_id UUID NOT NULL REFERENCES examinations(id) ON DELETE RESTRICT,
    attempt_id UUID,
    security_session_id UUID REFERENCES exam_security_sessions(id) ON DELETE RESTRICT,
    student_id UUID NOT NULL,
    actor_id UUID NOT NULL,
    actor_role VARCHAR(50),
    event_type VARCHAR(60) NOT NULL,
    severity VARCHAR(20) NOT NULL DEFAULT 'LOW' CHECK (severity IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    details VARCHAR(2000),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);

CREATE INDEX IF NOT EXISTS idx_esal_exam_time ON exam_security_audit_logs (exam_id, occurred_at DESC);
CREATE INDEX IF NOT EXISTS idx_esal_student_time ON exam_security_audit_logs (student_id, occurred_at DESC);

CREATE TRIGGER trg_exam_security_audit_logs_append_only
    BEFORE UPDATE OR DELETE ON exam_security_audit_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();

COMMENT ON TABLE exam_security_sessions IS 'Authoritative pre-exam security verification checklist and attempt security state machine.';
COMMENT ON TABLE exam_screen_share_sessions IS 'Tracks screen-sharing lifecycle and unexpected interruption events per examination session.';
COMMENT ON TABLE exam_termination_records IS 'Idempotent examination termination records with preserved answer counts and appeal workflow.';
COMMENT ON TABLE exam_security_audit_logs IS 'Append-only audit trail for warnings, locks, unlocks, screen-share losses, and terminations.';
