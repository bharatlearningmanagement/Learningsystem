CREATE TABLE IF NOT EXISTS export_audit_logs (
    id              UUID PRIMARY KEY,
    actor_id        UUID         NOT NULL,
    actor_role      VARCHAR(60)  NOT NULL,
    resource_key    VARCHAR(80)  NOT NULL,
    format          VARCHAR(16)  NOT NULL,
    scope           VARCHAR(32)  NOT NULL,
    record_count    BIGINT       NOT NULL DEFAULT 0,
    columns_json    TEXT         NOT NULL,
    query_digest    VARCHAR(128) NOT NULL,
    outcome         VARCHAR(24)  NOT NULL,
    details         TEXT,
    occurred_at     TIMESTAMPTZ  NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_auth_export_audit_actor
    ON export_audit_logs (actor_id, occurred_at DESC);
