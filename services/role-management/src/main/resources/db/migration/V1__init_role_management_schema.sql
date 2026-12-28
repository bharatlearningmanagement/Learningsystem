-- =========================================================================
-- V1: role_management schema ownership migration (non-destructive)
-- Preserves all primary keys, foreign keys, audit logs, approval history,
-- role assignments, and department hierarchies.
-- Does NOT drop any tables in exam_management or auth_db.
-- =========================================================================

CREATE SCHEMA IF NOT EXISTS role_management;

-- Ensure helper trigger functions exist in role_management schema
CREATE OR REPLACE FUNCTION role_management.set_updated_at()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    NEW.updated_at = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$;

CREATE OR REPLACE FUNCTION role_management.prevent_history_mutation()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Append-only audit/history table % cannot be modified or deleted', TG_TABLE_NAME;
END;
$$;

-- Note: Target database is role_db (schema: role_management).
-- Before cutting over traffic from exam_db, run the data-copy & reconciliation
-- script in docs/database-migration-runbook.md.

CREATE TABLE IF NOT EXISTS role_management.migration_reconciliation_log (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    table_name VARCHAR(120) NOT NULL,
    source_count BIGINT NOT NULL,
    target_count BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('MATCH', 'MISMATCH', 'PENDING')),
    checked_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    notes VARCHAR(500)
);
