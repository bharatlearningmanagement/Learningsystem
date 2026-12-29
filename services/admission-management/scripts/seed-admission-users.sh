#!/usr/bin/env bash
set -euo pipefail

# Creates CONSULTANT, TEAMLEADER, and VENDOR users for both universities
# through the running auth-service (preserving AES-256-GCM encryption & BCrypt hashing).
#
# Usage:
#   export ADMIN_TOKEN="<PLATFORM_SUPER_ADMIN_JWT>"
#   export DEFAULT_PASSWORD="<StrongPassword>"
#   ./admission-management/scripts/seed-admission-users.sh

GATEWAY_URL="${GATEWAY_URL:-http://localhost:8080}"
ADMIN_TOKEN="${ADMIN_TOKEN:-}"
DEFAULT_PASSWORD="${DEFAULT_PASSWORD:-}"

if [[ -z "$ADMIN_TOKEN" || -z "$DEFAULT_PASSWORD" ]]; then
  echo "Usage: ADMIN_TOKEN=<jwt> DEFAULT_PASSWORD=<password> $0"
  exit 1
fi

ASU_ID="41000000-0000-4000-8000-000000000001"
HGU_ID="41000000-0000-4000-8000-000000000002"

create_user() {
  local full_name="$1"
  local email="$2"
  local role="$3"
  local uni_id="$4"

  echo "Creating $role: $email ($uni_id)"
  curl -sf -X POST "${GATEWAY_URL}/api/auth/admin/users" \
    -H "Authorization: Bearer ${ADMIN_TOKEN}" \
    -H "Content-Type: application/json" \
    -H "X-Tenant-Id: ${uni_id}" \
    -d "{
      \"fullName\": \"${full_name}\",
      \"email\": \"${email}\",
      \"password\": \"${DEFAULT_PASSWORD}\",
      \"role\": \"${role}\"
    }" || echo "  (already exists or skipped: ${email})"
}

# Apex State University (ASU)
create_user "ASU Consultant Admin"  "consultant@apexstate.edu"     "CONSULTANT"  "$ASU_ID"
create_user "ASU Team Leader"       "teamleader@apexstate.edu"     "TEAMLEADER"  "$ASU_ID"
create_user "ASU Vendor Executive"  "vendor@apexstate.edu"         "VENDOR"      "$ASU_ID"

# Horizon Global University (HGU)
create_user "HGU Consultant Admin"  "consultant@horizonglobal.edu" "CONSULTANT"  "$HGU_ID"
create_user "HGU Team Leader"       "teamleader@horizonglobal.edu" "TEAMLEADER"  "$HGU_ID"
create_user "HGU Vendor Executive"  "vendor@horizonglobal.edu"     "VENDOR"      "$HGU_ID"

echo "Done. Next, map each created userId to its university in Role Management (or via /api/v1/tenant/assignments)."
