# EMUMS Role Management Service

Authoritative microservice for roles, permissions, user-university assignments, department hierarchy, multi-stage approvals, and tenant security audit logs.

## Package & Port
- Java package: `com.lms.exam.role`
- Default port: `8083`
- Java `21` / Spring Boot `4.2.1`

## Build & Test
```bash
./mvnw test
./mvnw package -DskipTests
```

## Key API Endpoints
- `/api/v1/roles/master` — 12 canonical Role Master entries
- `/api/v1/tenant/permissions` — granular permissions
- `/api/v1/tenant/roles` — system & university-scoped custom roles
- `/api/v1/tenant/role-assignments` — assign/revoke roles
- `/api/v1/tenant/assignments/**` — user-university memberships
- `/api/v1/tenant/my-universities`, `/api/v1/tenant/context`, `/api/v1/tenant/switch`
- `/api/v1/departments/**` (aliases: `/api/v1/academic/departments/**`, `/api/v1/role-management/departments/**`)
- `/api/v1/approvals/**` (alias: `/api/v1/role-management/approvals/**`)
- `/api/v1/role-management/audit-logs`

## Authentication Ownership
Passwords, password resets, login, logout, and JWT issuance remain exclusively in `auth-service`.
