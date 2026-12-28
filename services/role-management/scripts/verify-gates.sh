#!/usr/bin/env bash
set -euo pipefail

# EMUMS Role Management — Local Runtime Gate Verification Script
# Verifies Gates 2, 3, and 4 against local PostgreSQL (role_db) and running services.
# Usage:
#   export DB_PASSWORD='<your-postgres-password>'
#   export BEARER_TOKEN='<optional-valid-jwt-for-smoke-tests>'
#   bash role-management/scripts/verify-gates.sh

DB_HOST="${DB_HOST:-localhost}"
DB_PORT="${DB_PORT:-5432}"
DB_USER="${DB_USER:-postgres}"
ROLE_DB="${ROLE_DB:-role_db}"
GATEWAY_URL="${GATEWAY_URL:-http://localhost:8080}"
ROLE_URL="${ROLE_URL:-http://localhost:8083}"

echo "=== GATE 2: PostgreSQL role_db Schema & Reconciliation Check ==="
PGPASSWORD="${DB_PASSWORD:-examProject@1987}" psql -h "$DB_HOST" -p "$DB_PORT" -U "$DB_USER" -d "$ROLE_DB" -v ON_ERROR_STOP=1 <<'SQL'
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

SELECT COUNT(*) AS orphan_role_assignments
FROM role_management.user_university_role_assignments ura
LEFT JOIN role_management.user_university_assignments uua ON uua.id = ura.assignment_id
WHERE uua.id IS NULL;

SELECT COUNT(*) AS orphan_parent_departments
FROM role_management.academic_departments d
LEFT JOIN role_management.academic_departments p ON p.id = d.parent_department_id
WHERE d.parent_department_id IS NOT NULL AND p.id IS NULL;
SQL

echo ""
echo "=== GATE 3: Service Health Checks ==="
curl -sf "$ROLE_URL/actuator/health" && echo "  [OK] role-management-service"
curl -sf "$GATEWAY_URL/actuator/health" && echo "  [OK] api-gateway"

if [[ -n "${BEARER_TOKEN:-}" ]]; then
  echo ""
  echo "=== GATE 4: Authenticated Gateway Smoke Checks ==="
  curl -sf -H "Authorization: Bearer $BEARER_TOKEN" "$GATEWAY_URL/api/v1/roles/master" > /dev/null && echo "  [OK] /api/v1/roles/master"
  curl -sf -H "Authorization: Bearer $BEARER_TOKEN" "$GATEWAY_URL/api/v1/departments" > /dev/null && echo "  [OK] /api/v1/departments"
  curl -sf -H "Authorization: Bearer $BEARER_TOKEN" "$GATEWAY_URL/api/v1/academic/approvals" > /dev/null && echo "  [OK] /api/v1/academic/approvals"
else
  echo ""
  echo "[SKIP] Set BEARER_TOKEN to run authenticated Gate 4 smoke checks."
fi

echo ""
echo "=== Done ==="
