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
| `EMUMS-BUG-0008` | MEDIUM | `frontend` | **CLOSED** | `DepartmentsPage` listing/filter sync fixed; remaining `ApprovalWorkflowsPage` tab & `filterType` sync completed under `QA-07` |
| `QA-01` | MEDIUM | `role-management`, `exam-management` | **CLOSED** | Escaped SQL `LIKE` wildcards (`\`, `%`, `_`) via `JdbcUnifiedQueryBuilder.escapeLike(...)` + `ESCAPE '\'` across 6 services; verified by `DepartmentServiceLikeEscapeTest` (1/1) & `LikeWildcardEscapingTest` (5/5) |
| `QA-02` | MEDIUM | `api-gateway` / QA | **CLOSED** | Standardized Surefire filter (`-Dtest='!*IntegrationTest,*Test,*Tests' -Dsurefire.failIfNoSpecifiedTests=false`) in `run-qa-baseline.sh`; verified `api-gateway` tests run (2/2 pass) |
| `QA-06` | **HIGH** | `frontend` | **CLOSED** | Added `exportJobBase: "/v1/exports/jobs"` across all 12 `exam-management` `useUnifiedQuery` pages (14 hooks; conditional in `AcademicMastersPage` for `tab !== "departments"`); verified by `qa-remediation.test.ts` (3/3 pass) and `npm --prefix frontend run build` (exit 0) |
| `QA-07` | MEDIUM | `frontend` | **CLOSED** | Synced `ApprovalWorkflowsPage` Inbox tabs (`approvals`, `submissions`, `returned`, `history`) and `Module / Type` (`entityType`) filter with `uq` filters via `approvalWorkflowFilters.ts`; verified by `qa-remediation.test.ts` (3/3 pass) and `npm --prefix frontend run build` (exit 0) |
| `QA-08` | MEDIUM | `role-management`, `exam-management` | **CLOSED** | Added `tenantAccess.requireUniversityMatch(...)` to `DepartmentController` (`updateDepartment`, `departmentStatus`) and `ExamUnifiedQueryController` (`uniAuditQuery`, `uniAuditExport`); verified by `DepartmentControllerTenantIsolationTest` (2/2, module 27/27) and `ExamUnifiedQueryControllerTenantIsolationTest` (2/2, module 92/92) |
| `QA-09` | MEDIUM | `auth-service` | **CLOSED** | Extracted `JwtService.parseAndVerify` enforcing `issuer`/`audience` for `userId` & `organisationId` and added `.filter(User::isActive)` in `UserProfileController` (`me`, `changePassword`); verified by `JwtServiceTest` (3/3) and `UserProfileControllerTest` (2/2, module 15/15) |
| `QA-10` | LOW | `frontend` | **CLOSED** | Converted `ProfilePage`, `LmsPanelPage`, and management routes in `App.tsx` to `React.lazy(...)` + `<Suspense>`; verified by `npm --prefix frontend run build` (0 `INEFFECTIVE_DYNAMIC_IMPORT` warnings, main chunk reduced from `1,394.38 kB` to `783.29 kB`) and `qa-remediation.test.ts` |
