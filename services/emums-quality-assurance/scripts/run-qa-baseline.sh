#!/usr/bin/env bash
set -euo pipefail

echo "=== EMUMS Live Health & Auth Smoke Check ==="
for port in 8080 8081 8083 8084 5050; do
  code=$(curl -s -o /dev/null -w "%{http_code}" "http://localhost:${port}/actuator/health" || echo "000")
  echo "  localhost:${port}/actuator/health -> HTTP ${code}"
done

echo "=== Unauthenticated Protected Routes (Expect 401) ==="
for path in \
  /api/v1/admissions \
  /api/v1/users \
  /api/v1/departments \
  /api/v1/tenant/roles \
  /api/v1/exams \
  /api/v1/question-bank/versions \
  /api/v1/platform/tenants \
  /api/v1/saved-filters?pageKey=smoke \
  /auth/admin/users; do
  code=$(curl -s -o /dev/null -w "%{http_code}" "http://localhost:8080${path}" || echo "000")
  echo "  GET http://localhost:8080${path} -> HTTP ${code}"
done

echo "=== Actuator /env Lockout (Expect 401/403) ==="
for port in 8080 8081 8083 8084 5050; do
  code=$(curl -s -o /dev/null -w "%{http_code}" "http://localhost:${port}/actuator/env" || echo "000")
  echo "  localhost:${port}/actuator/env -> HTTP ${code}"
done

# Standardized Maven unit-test filter (includes api-gateway *Tests.java plural classes):
#   mvn -f <module>/pom.xml test -Dtest='!*IntegrationTest,*Test,*Tests' -Dsurefire.failIfNoSpecifiedTests=false
echo "=== Recommended Unit Test Filter (QA-02) ==="
echo "  mvn -f <module>/pom.xml test -Dtest='!*IntegrationTest,*Test,*Tests' -Dsurefire.failIfNoSpecifiedTests=false"
