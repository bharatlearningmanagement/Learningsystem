-- V6: GAP-004 — Track cross-service user provisioning operations for safe retry & reconciliation
-- Non-destructive migration preventing lost partial failures between auth_db and role_db.

CREATE TABLE IF NOT EXISTS role_management.provisioning_operations (
    id              UUID PRIMARY KEY,
    idempotency_key VARCHAR(120) NOT NULL UNIQUE,
    university_id   UUID NOT NULL,
    target_user_id  UUID NULL,
    role_code       VARCHAR(60) NOT NULL,
    status          VARCHAR(40) NOT NULL,
    error_message   TEXT NULL,
    attempts        INT NOT NULL DEFAULT 1,
    created_by      UUID NOT NULL,
    created_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at      TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_provisioning_ops_status CHECK (status IN ('PENDING', 'IDENTITY_CREATED', 'COMPLETED', 'FAILED', 'COMPENSATED'))
);

CREATE INDEX IF NOT EXISTS idx_provisioning_ops_uni_status
    ON role_management.provisioning_operations (university_id, status);
