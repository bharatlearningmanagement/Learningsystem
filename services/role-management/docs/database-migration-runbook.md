# Database Migration & Reconciliation Runbook (`role-management`)

This runbook documents the safe, non-destructive migration of role, permission, user-university assignment, department, approval, and security audit tables from `exam_db` (`exam_management`) to `role_db` (`role_management`).

## 1. Pre-Migration Backup

```bash
pg_dump -h localhost -U postgres -d exam_db -n exam_management -F c -f backup_exam_management_pre_role_migration.dump
pg_dump -h localhost -U postgres -d auth_db -F c -f backup_auth_db_pre_role_migration.dump
```

## 2. Tables in Scope

| Table | Source Schema | Primary Key | Notes |
| --- | --- | --- | --- |
| `roles` | `exam_management` | `role_id` | 12 canonical Role Master entries (`V37`) |
| `tenant_permissions` | `exam_management` | `id` | Granular RBAC permissions (`V30`) |
| `tenant_roles` | `exam_management` | `id` | System & university custom roles (`V30`) |
| `tenant_role_permissions` | `exam_management` | `(role_id, permission_id)` | Role-permission mapping (`V30`) |
| `user_university_assignments` | `exam_management` | `id` | Global user-university memberships (`V30`) |
| `user_university_assignment_history` | `exam_management` | `id` | Append-only membership history (`V30`) |
| `user_university_role_assignments` | `exam_management` | `id` | Scoped role assignments (`V30`) |
| `user_university_role_history` | `exam_management` | `id` | Append-only role audit trail (`V30`) |
| `tenant_security_audit_logs` | `exam_management` | `id` | Append-only security audit trail (`V30`) |
| `academic_departments` | `exam_management` | `id` | Hierarchical departments (`V21`, `V33`) |
| `approval_workflows` | `exam_management` | `id` | Multi-stage approval state (`V28`) |
| `approval_history` | `exam_management` | `id` | Append-only approval transitions (`V28`) |

## 3. Record-Count Reconciliation Query

```sql
SELECT 'roles' AS table_name,
       (SELECT COUNT(*) FROM exam_management.roles) AS source_count,
       (SELECT COUNT(*) FROM role_management.roles) AS target_count
UNION ALL
SELECT 'tenant_permissions',
       (SELECT COUNT(*) FROM exam_management.tenant_permissions),
       (SELECT COUNT(*) FROM role_management.tenant_permissions)
UNION ALL
SELECT 'tenant_roles',
       (SELECT COUNT(*) FROM exam_management.tenant_roles),
       (SELECT COUNT(*) FROM role_management.tenant_roles)
UNION ALL
SELECT 'tenant_role_permissions',
       (SELECT COUNT(*) FROM exam_management.tenant_role_permissions),
       (SELECT COUNT(*) FROM role_management.tenant_role_permissions)
UNION ALL
SELECT 'user_university_assignments',
       (SELECT COUNT(*) FROM exam_management.user_university_assignments),
       (SELECT COUNT(*) FROM role_management.user_university_assignments)
UNION ALL
SELECT 'user_university_role_assignments',
       (SELECT COUNT(*) FROM exam_management.user_university_role_assignments),
       (SELECT COUNT(*) FROM role_management.user_university_role_assignments)
UNION ALL
SELECT 'academic_departments',
       (SELECT COUNT(*) FROM exam_management.academic_departments),
       (SELECT COUNT(*) FROM role_management.academic_departments)
UNION ALL
SELECT 'approval_workflows',
       (SELECT COUNT(*) FROM exam_management.approval_workflows),
       (SELECT COUNT(*) FROM role_management.approval_workflows)
UNION ALL
SELECT 'approval_history',
       (SELECT COUNT(*) FROM exam_management.approval_history),
       (SELECT COUNT(*) FROM role_management.approval_history);
```

## 4. Cutover Procedure

1. Create target database `role_db` (if not already present) and deploy `role-management-service` on port `8083` pointing at `jdbc:postgresql://localhost:5432/role_db` with schema `role_management`.
2. Smoke test `/actuator/health`, `/api/v1/role-management/roles/master`, `/api/v1/tenant/roles`, `/api/v1/departments`.
3. Update `api-gateway` route `role-management-service` to point to `http://localhost:8083` (or `ROLE_MANAGEMENT_SERVICE_URL`).
4. Verify no competing writers remain in `exam-management` for roles/permissions/departments.
5. After soak period, retire duplicate endpoints in `exam-management` and `auth-service` (`DepartmentController`).

## 5. Rollback Procedure

1. Switch `api-gateway` routes back to `examination-management-service` (`http://localhost:5050`).
2. Because no tables in `exam_management` or `auth_db` are dropped during cutover, rollback is instantaneous and lossless.
3. If needed, restore from `backup_exam_management_pre_role_migration.dump` with `pg_restore`.
