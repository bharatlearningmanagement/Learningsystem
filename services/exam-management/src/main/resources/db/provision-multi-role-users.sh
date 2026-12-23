#!/usr/bin/env bash
# ============================================================================
# PROVISION MULTIPLE USERS ACROSS ALL ROLES & MAP TO UNIVERSITIES
# Uses:
#   - POST /api/auth/register        (for STUDENT accounts)
#   - POST /api/auth/admin/users     (for privileged roles, requires ADMIN/SUPER_ADMIN JWT)
#
# Usage:
#   ADMIN_TOKEN="<super-admin-or-admin-jwt>" bash provision-multi-role-users.sh
# ============================================================================
set -euo pipefail

GATEWAY_URL="${GATEWAY_URL:-http://localhost:8080}"
DEFAULT_PASSWORD="${DEFAULT_PASSWORD:-Pass@12345}"

# Create multiple STUDENT accounts (public endpoint — no token needed)
echo "=== Creating STUDENT accounts ==="
for spec in \
  "Aarav Sharma|student1@apexstate.edu" \
  "Diya Patel|student2@apexstate.edu" \
  "Kabir Nair|student3@apexstate.edu" \
  "Ananya Verma|student1@horizonglobal.edu" \
  "Rohan Iyer|student2@horizonglobal.edu"
do
  IFS='|' read -r name email <<< "$spec"
  code=$(curl -s -o /tmp/lms_reg.json -w "%{http_code}" -X POST "${GATEWAY_URL}/api/auth/register" \
    -H "Content-Type: application/json" \
    -d "{\"fullName\":\"${name}\",\"email\":\"${email}\",\"password\":\"${DEFAULT_PASSWORD}\",\"role\":\"STUDENT\"}")
  echo "  STUDENT ${email} -> HTTP ${code}"
done

if [[ -z "${ADMIN_TOKEN:-}" ]]; then
  echo ""
  echo "ADMIN_TOKEN not set. Export a SUPER_ADMIN or ADMIN JWT to create privileged roles:"
  echo "  ADMIN_TOKEN='<jwt>' bash $0"
  exit 0
fi

echo ""
echo "=== Creating Privileged Role accounts ==="
for spec in \
  "Platform Admin One|platform.admin1@saas.edu|PLATFORM_SUPER_ADMIN" \
  "Multi Uni Admin One|multi.admin1@saas.edu|MULTI_UNIVERSITY_ADMIN" \
  "Multi Uni Admin Two|multi.admin2@saas.edu|MULTI_UNIVERSITY_ADMIN" \
  "ASU University Admin|uni.admin@apexstate.edu|UNIVERSITY_ADMIN" \
  "HGU University Admin|uni.admin@horizonglobal.edu|UNIVERSITY_ADMIN" \
  "CSE Dept Admin|dept.cse@apexstate.edu|DEPARTMENT_ADMIN" \
  "ECE Dept Admin|dept.ece@apexstate.edu|DEPARTMENT_ADMIN" \
  "IT Dept Admin|dept.it@horizonglobal.edu|DEPARTMENT_ADMIN" \
  "ASU Exam Controller 1|controller1@apexstate.edu|EXAM_CONTROLLER" \
  "ASU Exam Controller 2|controller2@apexstate.edu|EXAM_CONTROLLER" \
  "HGU Exam Controller|controller1@horizonglobal.edu|EXAM_CONTROLLER" \
  "Examiner One|examiner1@apexstate.edu|EXAMINER" \
  "Examiner Two|examiner2@apexstate.edu|EXAMINER" \
  "Examiner Three|examiner3@horizonglobal.edu|EXAMINER" \
  "Proctor One|proctor1@apexstate.edu|PROCTOR" \
  "Proctor Two|proctor2@apexstate.edu|PROCTOR" \
  "Proctor Three|proctor3@horizonglobal.edu|PROCTOR"
do
  IFS='|' read -r name email role <<< "$spec"
  code=$(curl -s -o /tmp/lms_reg.json -w "%{http_code}" -X POST "${GATEWAY_URL}/api/auth/admin/users" \
    -H "Authorization: Bearer ${ADMIN_TOKEN}" \
    -H "Content-Type: application/json" \
    -d "{\"fullName\":\"${name}\",\"email\":\"${email}\",\"password\":\"${DEFAULT_PASSWORD}\",\"role\":\"${role}\"}")
  echo "  ${role} ${email} -> HTTP ${code} $([[ "$code" -ge 400 ]] && cat /tmp/lms_reg.json || true)"
done

echo ""
echo "Done. Next, map the created user UUIDs to universities & roles using:"
echo "  exam-management/src/main/resources/db/user-university-role-mappings.sql"
echo "or POST ${GATEWAY_URL}/api/v1/tenant/assignments"
