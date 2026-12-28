-- =========================================================================
-- Data Copy & Reconciliation Script: exam_db.exam_management -> role_db.role_management
-- Run AFTER Flyway V1 & V2 have been applied on role_db.
-- Requires postgres_fdw (or export/import via pg_dump --data-only).
-- Does NOT drop or modify any tables in exam_db.
-- =========================================================================

-- Step 1: Example pg_dump / psql commands (execute from shell):
--
--   pg_dump -h localhost -U postgres -d exam_db -n exam_management --data-only --column-inserts \
--     -t exam_management.universities \
--     -t exam_management.academic_departments \
--     -t exam_management.tenant_permissions \
--     -t exam_management.tenant_roles \
--     -t exam_management.tenant_role_permissions \
--     -t exam_management.roles \
--     -t exam_management.user_university_assignments \
--     -t exam_management.user_university_assignment_history \
--     -t exam_management.user_university_role_assignments \
--     -t exam_management.user_university_role_history \
--     -t exam_management.tenant_security_audit_logs \
--     -t exam_management.approval_workflows \
--     -t exam_management.approval_history \
--     > role_management_data_export.sql
--
--   sed 's/exam_management\./role_management\./g' role_management_data_export.sql | \
--     psql -h localhost -U postgres -d role_db -v ON_ERROR_STOP=1

-- Step 2: Post-load sequence sync & reconciliation check on role_db:
SELECT setval(
    pg_get_serial_sequence('role_management.roles', 'role_id'),
    COALESCE((SELECT MAX(role_id) FROM role_management.roles), 1),
    EXISTS (SELECT 1 FROM role_management.roles)
);

-- Verify zero orphaned role assignments and record counts in role_db:
SELECT 'universities' AS table_name, COUNT(*) AS row_count FROM role_management.universities
UNION ALL SELECT 'academic_departments', COUNT(*) FROM role_management.academic_departments
UNION ALL SELECT 'roles', COUNT(*) FROM role_management.roles
UNION ALL SELECT 'tenant_permissions', COUNT(*) FROM role_management.tenant_permissions
UNION ALL SELECT 'tenant_roles', COUNT(*) FROM role_management.tenant_roles
UNION ALL SELECT 'tenant_role_permissions', COUNT(*) FROM role_management.tenant_role_permissions
UNION ALL SELECT 'user_university_assignments', COUNT(*) FROM role_management.user_university_assignments
UNION ALL SELECT 'user_university_role_assignments', COUNT(*) FROM role_management.user_university_role_assignments
UNION ALL SELECT 'approval_workflows', COUNT(*) FROM role_management.approval_workflows
UNION ALL SELECT 'approval_history', COUNT(*) FROM role_management.approval_history
UNION ALL SELECT 'tenant_security_audit_logs', COUNT(*) FROM role_management.tenant_security_audit_logs;

-- Verify referential integrity (must return 0 rows):
SELECT ura.id AS orphan_role_assignment_id
FROM role_management.user_university_role_assignments ura
LEFT JOIN role_management.user_university_assignments uua ON uua.id = ura.assignment_id
WHERE uua.id IS NULL;

SELECT d.id AS orphan_parent_department_id
FROM role_management.academic_departments d
LEFT JOIN role_management.academic_departments p ON p.id = d.parent_department_id
WHERE d.parent_department_id IS NOT NULL AND p.id IS NULL;
