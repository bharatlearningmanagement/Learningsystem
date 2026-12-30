# EMUMS Autonomous Code Review & QA Report (Latest)

- **Run Timestamp (UTC):** `2026-12-30T10:44:44Z`
- **Git Repo Root:** `/Users/vivekksrivastava/Learningsystem`
- **Branch / HEAD Commit:** `iimt_specific` @ `b634b73` (`GUI Specific changes`)
- **Modules Reviewed:** `emums-query-common`, `api-gateway`, `auth-service`, `role-management`, `admission-management`, `exam-management`, `frontend` (none have independent `.git` dirs; tracked under parent repo)
- **Working Tree:** 26 modified tracked files (all Surefire reports under `target/surefire-reports/`), 1 untracked directory (`services/emums-quality-assurance/agents/`)
- **Reviewer Mode:** Read-only code review (no application source code modified)

---

## 1. Live Service Health & Security Smoke Checks

Command: `bash /Users/vivekksrivastava/Learningsystem/services/emums-quality-assurance/scripts/run-qa-baseline.sh` (exit `0`)

| Check Category | Passed / Total | Details |
| --- | --- | --- |
| `/actuator/health` (expect `200`) | **5 / 5** | `:8080`, `:8081`, `:8083`, `:8084`, `:5050` → all HTTP `200` |
| Unauthenticated Protected Routes via `:8080` (expect `401`) | **9 / 9** | `/api/v1/admissions`, `/api/v1/users`, `/api/v1/departments`, `/api/v1/tenant/roles`, `/api/v1/exams`, `/api/v1/question-bank/versions`, `/api/v1/platform/tenants`, `/api/v1/saved-filters?pageKey=smoke`, `/auth/admin/users` → all HTTP `401` |
| `/actuator/env` Lockout (expect `401`/`403`) | **5 / 5** | `:8080`, `:8081`, `:8083`, `:8084`, `:5050` → all HTTP `401` |

---

## 2. Unit Tests & Frontend Build Results

Backend command pattern: `mvn -f <module>/pom.xml test -Dtest='!*IntegrationTest,*Test' -DfailIfNoTests=false -q`  
Only **freshly executed** Surefire XMLs generated during this run are counted as pass/fail below.

| Module | Exit | Fresh Suites | Tests | Failures | Errors | Skipped | Notes |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `emums-query-common` | `0` | 2 | 5 | 0 | 0 | 0 | Clean pass |
| `api-gateway` | `1` | 0 | 0 | 0 | 0 | 0 | Pattern `*Test, !*IntegrationTest` matched 0 tests (classes are named `*Tests.java` plural: `SecurityCorsTests`, `ApiGatewayApplicationTests`, `ExaminationRouteTests`). 6 stale XMLs on disk (6/6 pass) not re-run. |
| `auth-service` | `0` | 4 | 10 | 0 | 0 | 0 | Clean pass (3 stale XMLs on disk not re-run) |
| `role-management` | `0` | 7 | 24 | 0 | 0 | 0 | Clean pass |
| `admission-management` | `0` | 4 | 15 | 0 | 0 | 0 | Clean pass |
| `exam-management` | `0` | 24 | 71 | 0 | 0 | 0 | Clean pass. **Note:** 10 stale XMLs from `2026-12-28` remain on disk, including `ExamManagementApplicationTests` (36 tests, 4 failures) and `FlywayUpgradeTests` (5 tests, 1 failure, 3 errors) — not executed in this non-Docker pass. |
| `frontend` (`npm run build`) | `0` | — | — | — | — | — | `tsc -b && vite build` passed in `290ms`. Warnings: `index-dmrKqQPh.js` is `1,301.59 kB` (gzip `367.23 kB`, >500 kB limit); `INEFFECTIVE_DYNAMIC_IMPORT` on `src/modules/common/ProfilePage.tsx`. |

---

## 3. Clean Checks (No Issues Found)

- **Flyway migration numbering:** Sequential with **zero duplicate versions** across all services (`auth-service`: V1–V7, `role-management`: V1–V7, `admission-management`: V1–V2, `exam-management`: V1–V40).
- **Duplicate YAML keys:** None found after inspecting `api-gateway/src/main/resources/application.yaml` (initial parser hits were YAML sequence items under `routes:`).
- **Unified query LIKE escaping:** `emums-query-common/src/main/java/com/lms/exam/query/sql/JdbcUnifiedQueryBuilder.java` (lines 55–64, 142–150) properly escapes wildcards with `escapeLike(...)` and appends `ESCAPE '\'`.
- **Frontend binary Blob export handling:** `frontend/src/shared/query/useUnifiedQuery.ts` (lines 522–575) uses `responseType: "blob"`, detects `202` / `application/json` async job responses, and parses JSON error blobs safely before displaying errors.

---

## 4. Prioritized Actionable Findings (Safe Fixes)

| ID | Severity | Module | File Path & Line | Problem | Reproduction | Recommended Safe Fix |
| --- | --- | --- | --- | --- | --- | --- |
| **QA-01** | **MEDIUM** | `role-management`, `exam-management` | `role-management/src/main/java/com/lms/exam/role/service/DepartmentService.java:121`<br>`exam-management/src/main/java/com/lms/exam/tenantmanagement/service/TenantManagementService.java:148`<br>`exam-management/src/main/java/com/lms/exam/service/impl/ExaminationServiceImpl.java:187`<br>`exam-management/src/main/java/com/lms/exam/service/academic/AcademicMasterServiceImpl.java:720`<br>`exam-management/src/main/java/com/lms/exam/service/academic/SubjectMasterServiceImpl.java:130`<br>`exam-management/src/main/java/com/lms/exam/service/academic/UniversityMasterServiceImpl.java:181` | Unescaped SQL `LIKE` wildcard characters (`%`, `_`, `\`) in search parameters. Searching `%` matches all rows; `_` acts as a single-character wildcard (potential unexpected matches / heavy table scans). | Call list endpoint with `q=%` or `q=____` against departments, tenants, exams, subjects, academic masters, or universities. | Escape `\`, `%`, and `_` before wrapping with `%...%` and append `ESCAPE '\'` (matching `JdbcUnifiedQueryBuilder.escapeLike(...)`), ideally via a shared helper in `emums-query-common`. |
| **QA-02** | **MEDIUM** | `api-gateway` | `api-gateway/src/test/java/com/lms/exam/api/` (`SecurityCorsTests.java`, `ApiGatewayApplicationTests.java`, `ExaminationRouteTests.java`) | Baseline CI/QA filter `-Dtest='!*IntegrationTest,*Test'` skips all `api-gateway` tests and causes Surefire exit code `1` because test classes use the plural suffix `*Tests.java`. | Run `mvn -f api-gateway/pom.xml test -Dtest='!*IntegrationTest,*Test' -DfailIfNoTests=false`. | Standardize baseline test invocation to `-Dtest='!*IntegrationTest,*Test,*Tests'` with `-Dsurefire.failIfNoSpecifiedTests=false`, or standardize class naming. |
| **QA-03** | **MEDIUM** | `exam-management` | `exam-management/target/surefire-reports/TEST-com.lms.exam.ExamManagementApplicationTests.xml`<br>`exam-management/target/surefire-reports/TEST-com.lms.exam.FlywayUpgradeTests.xml` | Stale failing Surefire XMLs from `2026-12-28` (`4` failures in `ExamManagementApplicationTests`; `1` failure + `3` errors in `FlywayUpgradeTests`) remain tracked in git, obscuring current CI/test status. | Inspect `git status -s` and timestamps in `exam-management/target/surefire-reports/`. | Run `mvn test` / Testcontainers suite in a Docker-enabled environment to verify current pass status, and stop tracking `target/` build outputs in git (add to `.gitignore`). |
| **QA-04** | **LOW** | `frontend` | `frontend/src/modules/student/registry.ts` & `frontend/src/app/App.tsx` | Vite build warns: `INEFFECTIVE_DYNAMIC_IMPORT` for `ProfilePage.tsx` (both statically and dynamically imported) and main bundle `index-dmrKqQPh.js` is `1,301.59 kB` (>500 kB warning). | Run `npm --prefix frontend run build`. | Align `ProfilePage` to dynamic-only import (or static-only) and split large admin/common pages via `React.lazy` to reduce initial bundle size. |
| **QA-05** | **LOW** | `auth-service`, `admission-management`, `role-management`, `exam-management` | `auth-service/src/main/resources/application.yml:62-65`<br>`auth-service/src/main/java/com/lms/exam/auth/security/SecurityConfig.java:31`<br>`role-management/src/main/java/com/lms/exam/role/security/SecurityConfiguration.java:45`<br>`admission-management/src/main/java/com/lms/exam/admission/security/SecurityConfiguration.java:56`<br>`exam-management/src/main/java/com/lms/exam/config/SecurityConfiguration.java:45` | OpenAPI / Swagger UI (`/v3/api-docs/**`, `/swagger-ui/**`) is permitted unconditionally in default config across all backend services. | Access `/v3/api-docs` directly on service ports (`:8081`, `:8083`, `:8084`, `:5050`). | Disable `springdoc.api-docs.enabled` and `springdoc.swagger-ui.enabled` in production profiles (`application-prod.yml`). |

---

## 5. NEEDS_HUMAN_APPROVAL

The following items involve credential/secret rotation, auth-policy changes, or repo history/config changes and require explicit human approval before modification:

| ID | Severity | Module | File Path & Line | Problem | Recommended Action (Requires Approval) |
| --- | --- | --- | --- | --- | --- |
| **H-01** | **HIGH** | `auth-service` | `auth-service/src/main/resources/application.yml:16` | Hardcoded Jasypt-encrypted DB password (`ENC(PnVEG3PweSGFYN6...)`) committed in `application.yml` instead of `${DB_PASSWORD}` environment variable. | Migrate to `${DB_PASSWORD}` (no committed ciphertext) and rotate DB password + Jasypt master key in deployment secrets. |
| **H-02** | **HIGH** | `api-gateway`, `auth-service`, `role-management`, `admission-management`, `exam-management` | `api-gateway/src/main/resources/application.yaml:11`<br>`auth-service/src/main/resources/application.yml:12`<br>`role-management/src/main/resources/application.yml:7,24`<br>`admission-management/src/main/resources/application.yml:7,71`<br>`exam-management/src/main/resources/application.yml:11,38` | Committed plaintext default fallback passwords (`examProject@1987` for Redis/DB, `minioadmin` for MinIO in `admission-management`, `postgres` in `exam-management`). (Note: `exam-management` lines 145–146 already use empty defaults for MinIO.) | Remove non-empty secret defaults from base `application.yml` (keep local defaults only in gitignored `.env` / `application-local.yml`), enforce required env vars in prod, and rotate any shared credentials. |
| **H-03** | **MEDIUM** | `auth-service` | `auth-service/src/main/java/com/lms/exam/auth/security/SecurityConfig.java:29` | Broad `.requestMatchers("/auth/**").permitAll()` covers `/auth/admin/users/**` routes as well as login/reset routes. Currently mitigated by manual `authenticateStaff(authorization)` calls inside `AuthController.java` (lines 192–228) and gateway enforcement (`401` verified live), so no live bypass was found — but any new endpoint added under `/auth/admin/**` without the manual call would be exposed on direct port `:8081`. | Narrow `permitAll()` strictly to public auth endpoints (`/auth/login`, `/auth/refresh`, `/auth/forgot-password`, `/auth/reset-password`, etc.) and enforce JWT authentication in the Spring Security filter chain for `/auth/admin/**` and `/auth/students/**`. Requires careful auth-policy coordination with gateway/clients. |
