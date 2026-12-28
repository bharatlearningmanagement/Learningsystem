#!/usr/bin/env bash
set -euo pipefail

# Safely sync universities, academic_departments, user_university_assignments, and
# user_university_role_assignments from exam_db.exam_management -> role_db.role_management.
# Maps only matching columns and resolves tenant_roles.id by role CODE so UUID differences
# between exam_db and role_db never cause FK failures. Idempotent (safe to re-run).

DB_HOST="${DB_HOST:-localhost}"
DB_PORT="${DB_PORT:-5432}"
DB_USER="${DB_USER:-postgres}"
export PGPASSWORD="${DB_PASSWORD:-examProject@1987}"
TMP_DIR="$(mktemp -d)"
trap 'rm -rf "$TMP_DIR"' EXIT

echo "=== Exporting from exam_db.exam_management ==="
psql -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d exam_db -v ON_ERROR_STOP=1 -c \
  "\copy (SELECT id, organisation_id, tenant_key, code, name, status, is_default, created_at, updated_at FROM exam_management.universities) TO '$TMP_DIR/universities.csv' CSV HEADER"

psql -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d exam_db -v ON_ERROR_STOP=1 -c \
  "\copy (SELECT id, organisation_id, university_id, code, name, short_name, department_type, parent_department_id, head_of_department_user_id, contact_email, contact_phone, building_location, established_year, display_order, description, external_department_id, status, created_by, updated_by, created_at, updated_at, version FROM exam_management.academic_departments ORDER BY (parent_department_id IS NOT NULL), created_at) TO '$TMP_DIR/departments.csv' CSV HEADER"

psql -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d exam_db -v ON_ERROR_STOP=1 -c \
  "\copy (SELECT id, user_id, university_id, organisation_id, status, is_default, assigned_by, assigned_at, suspended_at, revoked_at, revoked_by, reason, created_at, updated_at, version FROM exam_management.user_university_assignments) TO '$TMP_DIR/uua.csv' CSV HEADER"

psql -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d exam_db -v ON_ERROR_STOP=1 -c \
  "\copy (SELECT ura.id, ura.assignment_id, ura.user_id, ura.university_id, ura.organisation_id, r.code AS role_code, ura.scope_type, ura.scope_ref_id, ura.status, ura.assigned_by, ura.assigned_at, ura.revoked_at, ura.revoked_by, ura.created_at, ura.updated_at FROM exam_management.user_university_role_assignments ura JOIN exam_management.tenant_roles r ON r.id = ura.role_id) TO '$TMP_DIR/uura.csv' CSV HEADER"

echo "=== Importing into role_db.role_management ==="
psql -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d role_db -v ON_ERROR_STOP=1 <<SQL
BEGIN;

CREATE TEMP TABLE stg_universities (
    id UUID, organisation_id UUID, tenant_key VARCHAR(100), code VARCHAR(50),
    name VARCHAR(200), status VARCHAR(20), is_default BOOLEAN,
    created_at TIMESTAMPTZ, updated_at TIMESTAMPTZ
);
\copy stg_universities FROM '$TMP_DIR/universities.csv' CSV HEADER
INSERT INTO role_management.universities (id, organisation_id, tenant_key, code, name, status, is_default, created_at, updated_at)
SELECT id, organisation_id, tenant_key, code, name, status, is_default, created_at, updated_at FROM stg_universities
ON CONFLICT (id) DO NOTHING;

CREATE TEMP TABLE stg_departments (
    id UUID, organisation_id UUID, university_id UUID, code VARCHAR(50), name VARCHAR(200),
    short_name VARCHAR(50), department_type VARCHAR(30), parent_department_id UUID,
    head_of_department_user_id UUID, contact_email VARCHAR(150), contact_phone VARCHAR(30),
    building_location VARCHAR(150), established_year INTEGER, display_order INTEGER,
    description TEXT, external_department_id UUID, status VARCHAR(20),
    created_by UUID, updated_by UUID, created_at TIMESTAMPTZ, updated_at TIMESTAMPTZ, version BIGINT
);
\copy stg_departments FROM '$TMP_DIR/departments.csv' CSV HEADER
INSERT INTO role_management.academic_departments (
    id, organisation_id, university_id, code, name, short_name, department_type,
    parent_department_id, head_of_department_user_id, contact_email, contact_phone,
    building_location, established_year, display_order, description, external_department_id,
    status, created_by, updated_by, created_at, updated_at, version
)
SELECT id, organisation_id, university_id, code, name, short_name, department_type,
       parent_department_id, head_of_department_user_id, contact_email, contact_phone,
       building_location, established_year, display_order, description, external_department_id,
       status, created_by, updated_by, created_at, updated_at, version
FROM stg_departments
ON CONFLICT (id) DO NOTHING;

CREATE TEMP TABLE stg_uua (
    id UUID, user_id UUID, university_id UUID, organisation_id UUID,
    status VARCHAR(20), is_default BOOLEAN, assigned_by UUID, assigned_at TIMESTAMPTZ,
    suspended_at TIMESTAMPTZ, revoked_at TIMESTAMPTZ, revoked_by UUID, reason VARCHAR(1000),
    created_at TIMESTAMPTZ, updated_at TIMESTAMPTZ, version BIGINT
);
\copy stg_uua FROM '$TMP_DIR/uua.csv' CSV HEADER
INSERT INTO role_management.user_university_assignments (
    id, user_id, university_id, organisation_id, status, is_default, assigned_by,
    assigned_at, suspended_at, revoked_at, revoked_by, reason, created_at, updated_at, version
)
SELECT id, user_id, university_id, organisation_id, status, is_default, assigned_by,
       assigned_at, suspended_at, revoked_at, revoked_by, reason, created_at, updated_at, version
FROM stg_uua
ON CONFLICT (id) DO NOTHING;

CREATE TEMP TABLE stg_uura (
    id UUID, assignment_id UUID, user_id UUID, university_id UUID, organisation_id UUID,
    role_code VARCHAR(80), scope_type VARCHAR(30), scope_ref_id UUID,
    status VARCHAR(20), assigned_by UUID, assigned_at TIMESTAMPTZ,
    revoked_at TIMESTAMPTZ, revoked_by UUID, created_at TIMESTAMPTZ, updated_at TIMESTAMPTZ
);
\copy stg_uura FROM '$TMP_DIR/uura.csv' CSV HEADER
INSERT INTO role_management.user_university_role_assignments (
    id, assignment_id, user_id, university_id, organisation_id,
    role_id, scope_type, scope_ref_id, status, assigned_by, assigned_at,
    revoked_at, revoked_by, created_at, updated_at
)
SELECT s.id, s.assignment_id, s.user_id, s.university_id, s.organisation_id,
       r.id, s.scope_type, s.scope_ref_id, s.status, s.assigned_by, s.assigned_at,
       s.revoked_at, s.revoked_by, s.created_at, s.updated_at
FROM stg_uura s
JOIN role_management.tenant_roles r ON r.code = s.role_code AND r.university_id IS NULL
WHERE EXISTS (
    SELECT 1 FROM role_management.user_university_assignments a WHERE a.id = s.assignment_id
)
ON CONFLICT (id) DO NOTHING;

COMMIT;

SELECT u.code AS university_code, r.code AS role_code, COUNT(*) AS active_users
FROM role_management.user_university_assignments a
JOIN role_management.universities u ON u.id = a.university_id
LEFT JOIN role_management.user_university_role_assignments ura
  ON ura.assignment_id = a.id AND ura.status = 'ACTIVE'
LEFT JOIN role_management.tenant_roles r ON r.id = ura.role_id
WHERE a.status = 'ACTIVE'
GROUP BY u.code, r.code
ORDER BY u.code, r.code;
SQL
