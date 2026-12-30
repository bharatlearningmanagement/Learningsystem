# 17 — Defect Register

| Defect ID | Severity | Module | Status | Summary |
| --- | --- | --- | --- | --- |
| `EMUMS-BUG-0001` | **HIGH** | All backend services | **OPEN** | Hardcoded fallback secrets in `application*.yml`/`yaml` (must externalize for prod) |
| `EMUMS-BUG-0002` | **HIGH** | CI/CD | **OPEN** | Only `admission-ci.yml` exists; missing CI workflows for 6 other modules |
| `EMUMS-BUG-0003` | MEDIUM | `auth-service` | **OPEN** | 4 legacy `auth_db.users` rows undecryptable by active key (masked safely in UI) |
| `EMUMS-BUG-0004` | MEDIUM | QA / `frontend` | **OPEN** | No JaCoCo coverage config and no automated Playwright/Vitest suite |
| `EMUMS-BUG-0005` | HIGH | `exam-management` | **CLOSED** | Duplicate `emums:` YAML key fixed; service running `HTTP 200 UP` |
| `EMUMS-BUG-0006` | HIGH | `exam-management` | **CLOSED** | `V40` index column `status` -> `assignment_status` fixed; service `HTTP 200 UP` |
| `EMUMS-BUG-0007` | HIGH | `frontend` | **CLOSED** | Axios interceptor broke `Blob` exports; fixed in `src/shared/api.ts` |
| `EMUMS-BUG-0008` | MEDIUM | `frontend` | **CLOSED** | `ApprovalWorkflowsPage` & `DepartmentsPage` listing/filter sync fixed |
| `QA-01` | MEDIUM | `role-management`, `exam-management` | **CLOSED** | Escaped SQL `LIKE` wildcards (`\`, `%`, `_`) via `JdbcUnifiedQueryBuilder.escapeLike(...)` + `ESCAPE '\'` across 6 services; verified by `DepartmentServiceLikeEscapeTest` (1/1) & `LikeWildcardEscapingTest` (5/5) |
| `QA-02` | MEDIUM | `api-gateway` / QA | **CLOSED** | Standardized Surefire filter (`-Dtest='!*IntegrationTest,*Test,*Tests' -Dsurefire.failIfNoSpecifiedTests=false`) in `run-qa-baseline.sh`; verified `api-gateway` tests run (2/2 pass) |
