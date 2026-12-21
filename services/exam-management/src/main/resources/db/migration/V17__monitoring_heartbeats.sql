CREATE TABLE monitoring_sessions (
    id UUID PRIMARY KEY,
    attempt_id UUID NOT NULL UNIQUE REFERENCES exam_attempts(id) ON DELETE RESTRICT,
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    last_heartbeat_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);

CREATE TABLE monitoring_connection_interruptions (
    id UUID PRIMARY KEY,
    session_id UUID NOT NULL REFERENCES monitoring_sessions(id) ON DELETE RESTRICT,
    last_heartbeat_at TIMESTAMPTZ NOT NULL,
    reconnected_at TIMESTAMPTZ NOT NULL,
    CHECK (reconnected_at >= last_heartbeat_at)
);

CREATE INDEX idx_monitoring_interruptions_session
    ON monitoring_connection_interruptions (session_id, last_heartbeat_at DESC);
CREATE TRIGGER trg_monitoring_interruptions_append_only
    BEFORE UPDATE OR DELETE ON monitoring_connection_interruptions
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();
