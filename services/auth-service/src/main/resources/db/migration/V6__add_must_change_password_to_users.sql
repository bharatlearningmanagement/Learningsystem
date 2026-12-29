-- V6: GAP-007 — Support first-login forced password change for provisioned users
-- Non-destructive migration preserving all existing user accounts.

ALTER TABLE users
    ADD COLUMN IF NOT EXISTS must_change_password BOOLEAN NOT NULL DEFAULT FALSE;
