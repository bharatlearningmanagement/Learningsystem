# 07 — Architecture Audit

- **Service Boundaries:** Clean separation across `api-gateway`, `auth-service`, `role-management`, `admission-management`, and `exam-management`.
- **Shared Library:** `emums-query-common` (zero third-party runtime dependencies) eliminates duplicate query/export engines without adding a microservice or cross-service DB joins.
- **Academic Master Ownership:** Authoritative in `exam-management`; referenced by `admission-management` and `frontend`.
- **Confirmed Fixed:** Duplicate `emums:` YAML key in `exam-management/src/main/resources/application.yml` (`EMUMS-BUG-0005`).
