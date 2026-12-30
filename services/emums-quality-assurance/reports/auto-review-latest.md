# EMUMS Autonomous Code Review & QA Handoff Report (Stage 1)

- **Run Timestamp (UTC):** `2026-12-30T13:25:00Z`
- **Git Repo Root:** `/Users/vivekksrivastava/Learningsystem`
- **Branch / HEAD Commit:** `iimt_specific` @ `2380980`
- **Modules Reviewed (7):** `emums-query-common`, `api-gateway`, `auth-service`, `role-management`, `admission-management`, `exam-management`, `frontend`
- **Reviewer Mode:** Strictly READ-ONLY on all source, configuration, migration, and test files (only this handoff report written).
- **Duplicate YAML Key Check:** Clean (`0` duplicate keys across all 7 scanned `application*.yml`/`application*.yaml` files).
- **Flyway Version Check:** Clean (`0` duplicate migration versions across `auth-service` V1–V7, `role-management` V1–V8, `admission-management` V1–V2, `exam-management` V1–V40, `learning-management` V1).
- **SQL `LIKE` Escaping Check:** Verified clean across `JdbcUnifiedQueryBuilder` (`emums-query-common`) and all 6 services remediated under `QA-01`.

---

## 1. Live Baseline Results

Command: `cd /Users/vivekksrivastava/Learningsystem/services && bash emums-quality-assurance/scripts/run-qa-baseline.sh`
- *Sandbox behavior:* Standard sandbox blocks localhost networking (`HTTP 000000` on all checks). Retried with `BypassSandbox: true` (exit `0`).
- *Note:* An earlier run caught `auth-service` (`:8081`) / `exam-management` (`:5050`) mid-restart (`HTTP 000000`); the final steady-state baseline run completed with all 5 services up and locked down:

| Check Category | Passed / Total | Exact Observed HTTP Codes |
| --- | --- | --- |
| `/actuator/health` (expect `200`) | **5 / 5** | `:8080` → `200`, `:8081` → `200`, `:8083` → `200`, `:8084` → `200`, `:5050` → `200` |
| Unauthenticated Protected Routes via `:8080` (expect `401`) | **9 / 9** | `/api/v1/admissions` → `401`, `/api/v1/users` → `401`, `/api/v1/departments` → `401`, `/api/v1/tenant/roles` → `401`, `/api/v1/exams` → `401`, `/api/v1/question-bank/versions` → `401`, `/api/v1/platform/tenants` → `401`, `/api/v1/saved-filters?pageKey=smoke` → `401`, `/auth/admin/users` → `401` |
| `/actuator/env` Lockout (expect `401`/`403`) | **5 / 5** | `:8080` → `401`, `:8081` → `401`, `:8083` → `401`, `:8084` → `401`, `:5050` → `401` |

---

## 2. Unit Test & Frontend Build Matrix

Standardized filter: `-Dtest='!*IntegrationTest,*Test,*Tests' -Dsurefire.failIfNoSpecifiedTests=false`
- *Sandbox behavior:* In standard sandbox mode on JDK 25 (`25.0.3+9-LTS`), Mockito's `ByteBuddyAgent.installExternal` fails with `Could not self-attach to current VM using external process` and `ClamAvDocumentMalwareScannerTest` blocks on local `ServerSocket`. Re-running with `BypassSandbox: true` enables Mockito and local socket tests to execute cleanly.
- *Docker/Testcontainers:* Docker daemon `28.3.2` is present on host (`BypassSandbox: true`), but `ExamManagementApplicationTests` and `FlywayUpgradeTests` (full PostgreSQL/Kafka `@Testcontainers` suites) were excluded in the fast unit-test filter.

| Module | Exact Command | Sandbox Mode | Exit | Tests Run | Failures | Errors | Skipped | Notes |
| --- | --- | --- | --- | --- | --- | --- | --- | --- |
| `emums-query-common` | `mvn -f emums-query-common/pom.xml test -Dtest='!*IntegrationTest,*Test,*Tests' -Dsurefire.failIfNoSpecifiedTests=false` | Sandboxed | `0` | **5** | **0** | **0** | **0** | `ExportAndEvaluatorTest` (2), `UnifiedQueryValidatorAndSqlTest` (3) |
| `api-gateway` | `mvn -f api-gateway/pom.xml test -Dtest='!*IntegrationTest,*Test,*Tests' -Dsurefire.failIfNoSpecifiedTests=false` | Sandboxed | `0` | **2** | **0** | **0** | **0** | `SecurityCorsTests` (1), `ExaminationRouteTests` (1) |
| `auth-service` | `mvn -f auth-service/pom.xml test -Dtest='!*IntegrationTest,*Test,*Tests' -Dsurefire.failIfNoSpecifiedTests=false` | `BypassSandbox: true` | `0` | **10** | **0** | **0** | **0** | Sandboxed run failed with 10 Mockito agent errors; `BypassSandbox` passed 10/10 |
| `role-management` | `mvn -f role-management/pom.xml test -Dtest='!*IntegrationTest,*Test,*Tests' -Dsurefire.failIfNoSpecifiedTests=false` | `BypassSandbox: true` | `0` | **25** | **0** | **0** | **0** | Sandboxed run failed with 3 Mockito agent errors; `BypassSandbox` passed 25/25 |
| `admission-management` | `mvn -f admission-management/pom.xml test -Dtest='!*IntegrationTest,*Test,*Tests' -Dsurefire.failIfNoSpecifiedTests=false` | `BypassSandbox: true` | `0` | **15** | **0** | **0** | **0** | Sandboxed run failed with 3 Mockito agent errors; `BypassSandbox` passed 15/15 |
| `exam-management` | `mvn -f exam-management/pom.xml test -Dtest='!*IntegrationTest,!*ApplicationTests,!*FlywayUpgradeTests,*Test,*Tests' -Dsurefire.failIfNoSpecifiedTests=false` | `BypassSandbox: true` | `0` | **90** | **0** | **0** | **0** | Excludes Testcontainers `ExamManagementApplicationTests` & `FlywayUpgradeTests` |
| `frontend` | `npm --prefix frontend run build` | Sandboxed | `0` | — | — | — | — | `tsc -b && vite build` succeeded in `1.96s`; warnings for `>500 kB` chunk (`1,394.38 kB`) and 2 `INEFFECTIVE_DYNAMIC_IMPORT`s |

---

## SAFE_AUTO_FIX

Low-risk, non-destructive bugs with clear minimal fixes and unit/regression testability. None modify production secrets, applied Flyway migrations, or auth-policy boundaries.

### QA-06 — Async Export Job Polling 404 Across All `exam-management` Frontend Pages
- **Severity / Priority:** **HIGH** (P1)
- **Module:** `frontend`
- **Exact File & Line(s):**
  - `frontend/src/shared/query/useUnifiedQuery.ts:532-538`
  - `exam-management/src/main/java/com/lms/exam/query/ExamExportController.java:16-48`
  - Frontend consumers missing `exportJobBase: "/v1/exports/jobs"`:
    - `frontend/src/modules/common/ExamManagementDashboard.tsx:2739-2745`
    - `frontend/src/modules/common/ExamAssignmentDashboard.tsx:704-711`
    - `frontend/src/modules/common/AssessmentSchemesPage.tsx:88-94`
    - `frontend/src/modules/common/SubjectsPage.tsx:121-136`
    - `frontend/src/modules/common/UniversityMasterPage.tsx:258-264`
    - `frontend/src/modules/common/QuestionBankPage.tsx:109-115`
    - `frontend/src/modules/common/AcademicStructurePage.tsx:569-575`
    - `frontend/src/modules/common/StudentEnrolmentsPage.tsx:103-109`
    - `frontend/src/modules/common/AcademicMastersPage.tsx:633-650` (for `offerings`, `types`, `degrees`, `programmes`, `specialisations` — keep default for `departments`)
    - `frontend/src/modules/common/ApprovalWorkflowsPage.tsx:107-113`
    - `frontend/src/modules/common/PlatformAdminPage.tsx:83-98`
    - `frontend/src/modules/common/QuestionPaperBlueprintPage.tsx:80-86`
- **Evidence:** `useUnifiedQuery.ts:532` defaults `jobBase` to `` `${opts.endpointBase}/exports/jobs` ``. However, `exam-management`'s `ExamExportController` only mounts job status/download at `/api/v1/exports/jobs/{jobId}` and `/api/v1/exports/jobs/{jobId}/download` (unlike `role-management` and `admission-management`, which expose per-resource `/exports/jobs`). Any async export (`>500` rows or `async: true`) from those 12 `exam-management` pages polls a non-existent path (e.g. `/v1/exams/exports/jobs/{jobId}`) and fails with HTTP `404`.
- **Safe Minimal Fix Plan:** Pass `exportJobBase: "/v1/exports/jobs"` in all 12 `exam-management` `useUnifiedQuery` configurations (conditionally in `AcademicMastersPage.tsx` when `tab !== "departments"`).
- **Required Regression Test:** `npm --prefix frontend run build` passes cleanly, plus a static/unit verification that every `exam-management` `useUnifiedQuery` configuration resolves `exportJobBase` to `"/v1/exports/jobs"`.

### QA-07 — `ApprovalWorkflowsPage` Inbox Tabs & `Module / Type` Filter Disconnected from Unified Query List
- **Severity / Priority:** **MEDIUM** (P2)
- **Module:** `frontend`
- **Exact File & Line(s):**
  - `frontend/src/modules/common/ApprovalWorkflowsPage.tsx:91-94, 107-133, 349-369, 416-460`
- **Evidence:** The workflow list renders `uq.rows` (line 421), whereas the Inbox `<Tabs>` (`"approvals"`, `"submissions"`, `"returned"`, `"history"`, line 349) only update local `tab` state and the `Module / Type` `<TextField>` (`filterType`, line 355) only reloads the legacy `workflows` array used for counter cards. Selecting a tab or module filter never updates `uq` filters, leaving `uq.rows` unfiltered. (Partial/incomplete sync remaining after `EMUMS-BUG-0008`.)
- **Safe Minimal Fix Plan:** Update the `filterType` `onChange` handler to call `uq.upsertQuickFilter("entityType", "EQUALS", val)` and sync `tab` changes via `uq.applyFilters(...)` / `uq.upsertQuickFilter(...)` (`status` `IN` `["PENDING","IN_REVIEW"]` for `approvals`, `submittedBy` `EQUALS` `currentUserId` for `submissions`, `status` `EQUALS` `"RETURNED"` for `returned`, `status` `IN` `["APPROVED","REJECTED"]` for `history`).
- **Required Regression Test:** `npm --prefix frontend run build` passes cleanly and verify tab/dropdown changes update `uq.filters`.

### QA-08 — Missing `tenantAccess.requireUniversityMatch(...)` on `DepartmentController` Mutations and `ExamUnifiedQueryController` University Audit Endpoints
- **Severity / Priority:** **MEDIUM** (P2)
- **Module:** `role-management`, `exam-management`
- **Exact File & Line(s):**
  - `role-management/src/main/java/com/lms/exam/role/controller/DepartmentController.java:153-167` (`updateDepartment`, `departmentStatus`)
  - `exam-management/src/main/java/com/lms/exam/query/ExamUnifiedQueryController.java:130-135` (`uniAuditQuery`, `uniAuditExport`)
- **Evidence:** `DepartmentController.getDepartment` (`:140`) and `createDepartment` (`:148`) call `tenantAccess.requireUniversityMatch(...)`, but `updateDepartment` (`:155-159`) and `departmentStatus` (`:163-167`) do not. A tenant-scoped admin with `X-Tenant-Id` set to University A can update or deactivate a department belonging to University B in the same organisation. Similarly, `ExamUnifiedQueryController.uniAuditQuery` and `uniAuditExport` accept `@PathVariable UUID universityId` under `ACADEMIC_ROLES` without calling `tenantAccess.requireUniversityMatch(universityId)`.
- **Safe Minimal Fix Plan:**
  1. In `DepartmentController.updateDepartment` and `departmentStatus`, fetch `var existing = service.getDepartment(actor.organisationId(auth), id);` and call `tenantAccess.requireUniversityMatch(existing.universityId());` prior to mutation.
  2. In `ExamUnifiedQueryController`, inject `TenantAccessValidator` and call `tenantAccess.requireUniversityMatch(universityId);` in `uniAuditQuery` and `uniAuditExport`.
- **Required Regression Test:** Add unit tests in `role-management` and `exam-management` asserting `ApiException` (HTTP `403`) when `TenantContextHolder` is scoped to `uniA` and the target resource/path `universityId` is `uniB`.

### QA-09 — `auth-service` `JwtService.userId` / `organisationId` Omit `issuer`/`audience` Validation and `UserProfileController` Omits `isActive` Check
- **Severity / Priority:** **MEDIUM** (P2)
- **Module:** `auth-service`
- **Exact File & Line(s):**
  - `auth-service/src/main/java/com/lms/exam/auth/security/JwtService.java:57-95`
  - `auth-service/src/main/java/com/lms/exam/auth/controller/UserProfileController.java:58-80, 133-142`
- **Evidence:** `JwtService.role(token)` (`:58-63`) and `JwtService.sessionId(token)` (`:85-89`) verify `issuer` and `audience`, whereas `organisationId(token)` (`:66-73`) and `userId(token)` (`:75-82`) only parse the signed payload without checking `issuer` or `audience`. In `UserProfileController`, `me()` (`:59-65`) and `changePassword()` (`:69-80`) look up `users.findById(userId)` without filtering `.filter(User::isActive)`, allowing a deactivated account with a non-expired JWT to call `/auth/change-password`.
- **Safe Minimal Fix Plan:** Extract a private `Claims parseAndVerify(String token)` helper in `JwtService` validating `issuer` and `audience` for all four getters, and add `.filter(User::isActive)` in `UserProfileController.me` and `changePassword`.
- **Required Regression Test:** Add unit tests verifying `JwtService.userId`/`organisationId` reject mismatched `issuer`/`audience` and `UserProfileController` rejects inactive users with `401`.

### QA-10 — Vite Build Warnings: `INEFFECTIVE_DYNAMIC_IMPORT` (`ProfilePage.tsx`, `LmsPanelPage.tsx`) & Oversized Main Bundle (`1,394.38 kB`)
- **Severity / Priority:** **LOW** (P3)
- **Module:** `frontend`
- **Exact File & Line(s):**
  - `frontend/src/app/App.tsx:26, 34`
  - `frontend/src/modules/student/registry.ts:7-8`
- **Evidence:** `npm --prefix frontend run build` reports `[INEFFECTIVE_DYNAMIC_IMPORT]` for both `src/modules/common/ProfilePage.tsx` and `src/modules/lms/LmsPanelPage.tsx` (dynamically imported in `registry.ts`, statically imported in `App.tsx`), and emits `index-BGcwlQBz.js` at `1,394.38 kB` (gzip `386.88 kB`), above Vite's `500 kB` chunk limit. (Supersedes `QA-04` which pre-dated `LmsPanelPage.tsx`.)
- **Safe Minimal Fix Plan:** Convert `ProfilePage` and `LmsPanelPage` (and large admin route components) in `App.tsx` to `React.lazy(...)` wrapped in `<Suspense>`.
- **Required Regression Test:** `npm --prefix frontend run build` exits `0` with zero `INEFFECTIVE_DYNAMIC_IMPORT` warnings and reduced main chunk size.

---

## NEEDS_HUMAN_APPROVAL

Items requiring architectural decisions, production secret rotation/externalization, auth-policy coordination, or repo/CI infrastructure changes.

### H-04 — Cross-Tenant Bypass in `admission-management` via Unverified `X-Tenant-Id` Header & Missing JWT `iss`/`aud` Validation
- **Severity / Priority:** **CRITICAL / HIGH** (P0)
- **Module:** `admission-management`
- **Exact File & Line(s):**
  - `admission-management/src/main/java/com/lms/exam/admission/security/AdmissionActor.java:31-55`
  - `admission-management/src/main/java/com/lms/exam/admission/security/SecurityConfiguration.java:27-33`
  - `admission-management/src/test/java/com/lms/exam/admission/AdmissionActorSecurityTest.java:54-59`
  - `admission-management/src/main/java/com/lms/exam/admission/service/AdmissionService.java:507-527, 685-703`
  - `admission-management/src/main/java/com/lms/exam/admission/query/AdmissionUnifiedQueryService.java:328-334`
- **Evidence:** `auth-service` (`JwtService.java:44-54`) never writes a `universityId` claim into issued JWTs. `AdmissionActor.from(auth, headerTenantId)` checks `universityId` claim, finds `null`, and falls back directly to the client-supplied `X-Tenant-Id` header (`AdmissionActor.java:48-50`, explicitly codified in `AdmissionActorSecurityTest.headerTenantAcceptedWhenClaimMissing`). Neither `AdmissionService` nor `AdmissionUnifiedQueryService` validates with `role-management` (`user_university_assignments`) that the caller has an `ACTIVE` membership for that `universityId`. Consequently, any authenticated `UNIVERSITY_ADMIN`, `DEPARTMENT_ADMIN`, `ADMIN`, or `DEPARTMENT` user assigned to University A can read, export, and even execute Step 7 (`APPROVE`/`REJECT`) on University B's admissions by sending `X-Tenant-Id: <University_B_UUID>`. Additionally, `SecurityConfiguration.jwtDecoder` (`:27-33`) validates only HMAC signature/expiry and not `issuer` or `audience`.
- **Risk / Why Human Approval Is Needed:** Enforcing tenant membership validation in `admission-management` (e.g., via a `TenantContextFilter` calling `role-management` `/api/v1/tenant/context` or validating `iss`/`aud` in `JwtDecoder`) affects cross-service availability/failure modes (fail-closed `403`/`503` if `role-management` is down), controller/filter signatures, and existing test fixtures (`AdmissionActorSecurityTest`).
- **Recommended Action:** Implement authoritative tenant membership verification in `admission-management` (calling `role-management` `/api/v1/tenant/context` with the caller's JWT and `X-Tenant-Id` or caching verified memberships, failing closed when unauthorized/unavailable), update `AdmissionActorSecurityTest`, and enforce `issuer`/`audience` validation in `SecurityConfiguration.jwtDecoder`.

### H-05 — Null `X-Tenant-Id` Header Bypasses University Tenant Isolation in `TenantAccessValidator` & Query Scopes
- **Severity / Priority:** **HIGH** (P1)
- **Module:** `role-management`, `exam-management`
- **Exact File & Line(s):**
  - `role-management/src/main/java/com/lms/exam/role/validator/TenantAccessValidator.java:13-24`
  - `exam-management/src/main/java/com/lms/exam/tenantmanagement/context/TenantAccessValidator.java:11-22`
  - `exam-management/src/main/java/com/lms/exam/query/ExamUnifiedQueryController.java:376-422` (`orgUniScope`, `uniTableScope`, `examScope`)
  - `role-management/src/main/java/com/lms/exam/role/controller/DepartmentController.java:107-135`
  - `role-management/src/main/java/com/lms/exam/role/controller/UniversityUserController.java:108-133`
- **Evidence:** Both `TenantAccessValidator.requireUniversityMatch(UUID)` methods contain `if (context.universityId() == null) { return; }`. Because `TenantContextFilter` permits requests without `X-Tenant-Id`/`X-University-Id` (`universityId = null`, `platformAdmin = false`), any non-platform user (`UNIVERSITY_ADMIN`, `DEPARTMENT_ADMIN`, `EXAM_CONTROLLER`, `PROCTOR`, etc.) who omits `X-Tenant-Id` silently passes `requireUniversityMatch(...)` and omits `university_id = ?` in `orgUniScope`, `examScope`, `uniTableScope`, `DepartmentController`, and `UniversityUserController`, falling back solely to the shared `organisation_id`.
- **Risk / Why Human Approval Is Needed:** Rejecting `universityId == null` for non-platform/non-multi-university roles changes API contract expectations for any caller or test that omits `X-Tenant-Id`.
- **Recommended Action:** Require `X-Tenant-Id` (or auto-resolve the caller's single active university assignment server-side) for all non-`PLATFORM_SUPER_ADMIN`/`SUPER_ADMIN`/`MULTI_UNIVERSITY_ADMIN` roles in `TenantAccessValidator` and `ExamUnifiedQueryController`/`DepartmentController`/`UniversityUserController`.

### H-01 — Hardcoded Jasypt Ciphertext DB Password in `auth-service` (`EMUMS-BUG-0001`)
- **Severity / Priority:** **HIGH** (P1)
- **Module:** `auth-service`
- **Exact File & Line(s):** `auth-service/src/main/resources/application.yml:16`
- **Evidence:** `password: ENC(PnVEG3PweSGFYN6OVGMoO64jFK/CA06fJHLYDfbAxJuZp3QnnMR/xBsCiRVka47TQQn3kSw/tI8y/VuUM29Wrg==)` committed in base YAML.
- **Risk / Why Human Approval Is Needed:** Requires secret rotation (DB password and Jasypt master key) and deployment environment coordination.
- **Recommended Action:** Replace with `${DB_PASSWORD}` and rotate credentials.

### H-02 — Committed Plaintext Default Fallback Secrets Across 5 Modules (`EMUMS-BUG-0001`)
- **Severity / Priority:** **HIGH** (P1)
- **Module:** `api-gateway`, `auth-service`, `role-management`, `admission-management`, `exam-management`
- **Exact File & Line(s):**
  - `api-gateway/src/main/resources/application.yaml:11` (`examProject@1987`)
  - `auth-service/src/main/resources/application.yml:12` (`examProject@1987`)
  - `role-management/src/main/resources/application.yml:7, 24` (`examProject@1987`)
  - `admission-management/src/main/resources/application.yml:7, 70, 71` (`examProject@1987`, `minioadmin`)
  - `exam-management/src/main/resources/application.yml:11, 38` (`postgres`, `examProject@1987`)
- **Evidence:** Plaintext default passwords remain in base YAML files.
- **Risk / Why Human Approval Is Needed:** Removing default fallbacks impacts local dev startup without a `.env` / `application-local.yml` profile and requires credential rotation.
- **Recommended Action:** Remove non-empty secret defaults from base YAML, move dev defaults to gitignored `application-local.yml`/`.env`, and rotate shared passwords.

### H-03 — Broad `/auth/**` `permitAll()` in `auth-service`
- **Severity / Priority:** **MEDIUM** (P2)
- **Module:** `auth-service`
- **Exact File & Line(s):** `auth-service/src/main/java/com/lms/exam/auth/security/SecurityConfig.java:29`
- **Evidence:** `.requestMatchers("/auth/**", ...).permitAll()` exposes `/auth/admin/users/**`, `/auth/departments/**`, `/auth/groups/**`, `/auth/students/**`, `/auth/me`, `/auth/change-password` at the Spring Security filter layer (mitigated today by manual controller JWT checks and gateway `401` enforcement).
- **Risk / Why Human Approval Is Needed:** Spring Security filter-chain changes require coordination with `AuthController`/`DepartmentController`/`UserProfileController` and gateway integration tests.
- **Recommended Action:** Restrict `permitAll()` to `/auth/login`, `/auth/register`, `/auth/forgot-password`, `/auth/reset-password` and enforce JWT validation in Spring Security for remaining `/auth/**` endpoints.

### QA-03 / H-06 — Tracked `target/surefire-reports/` & Unexecuted Docker Testcontainers Suites
- **Severity / Priority:** **MEDIUM** (P2)
- **Module:** `exam-management` (and git hygiene across backend modules)
- **Exact File & Line(s):** `exam-management/target/surefire-reports/` (`ExamManagementApplicationTests.xml`, `FlywayUpgradeTests.xml`)
- **Evidence:** Stale `target/surefire-reports/` outputs remain tracked in git while Testcontainers suites (`ExamManagementApplicationTests`, `FlywayUpgradeTests`) are excluded from the unit-test baseline.
- **Risk / Why Human Approval Is Needed:** Modifying `.gitignore` / untracking committed `target/` artifacts and running full Testcontainers suites requires maintainer approval.
- **Recommended Action:** Execute `ExamManagementApplicationTests` and `FlywayUpgradeTests` against Docker (`28.3.2` verified available), add `**/target/` to `.gitignore`, and untrack committed `target/` files.

### QA-05 — Unconditional OpenAPI / Swagger UI Exposure in Default Profile
- **Severity / Priority:** **LOW** (P3)
- **Module:** `auth-service`, `role-management`, `admission-management`, `exam-management`
- **Exact File & Line(s):**
  - `auth-service/src/main/java/com/lms/exam/auth/security/SecurityConfig.java:30-31`, `application.yml:60-64`
  - `role-management/src/main/java/com/lms/exam/role/security/SecurityConfiguration.java:44-45`, `application.yml:67-69`
  - `admission-management/src/main/java/com/lms/exam/admission/security/SecurityConfiguration.java:56`, `application.yml:79-81`
  - `exam-management/src/main/java/com/lms/exam/config/SecurityConfiguration.java:44-45`, `application.yml:84-86`
- **Evidence:** `/v3/api-docs/**` and `/swagger-ui/**` are permitted unconditionally in default security configs.
- **Risk / Why Human Approval Is Needed:** Changing default behavior affects local developer API docs workflows.
- **Recommended Action:** Disable `springdoc.api-docs.enabled` and `springdoc.swagger-ui.enabled` in production profiles (`application-prod.yml`).

### H-07 — Missing CI Workflows for 6 Modules & No JaCoCo / Frontend Test Suites (`EMUMS-BUG-0002`, `EMUMS-BUG-0004`)
- **Severity / Priority:** **HIGH** (P1)
- **Module:** CI/CD, `frontend`, all backend modules
- **Exact File & Line(s):** `.github/workflows/admission-ci.yml` (sole workflow), `frontend/package.json` (no Vitest/Playwright), `*/pom.xml` (no `jacoco` plugin)
- **Evidence:** Only `admission-ci.yml` exists in `.github/workflows/`; no `jacoco` configuration exists in any backend `pom.xml`; `frontend/package.json` defines `dev`, `build`, `lint`, `preview` only.
- **Risk / Why Human Approval Is Needed:** CI/CD pipeline creation and test-framework tooling decisions require maintainer sign-off.
- **Recommended Action:** Add GitHub Actions workflows for all 7 modules, configure JaCoCo coverage gates, and add Vitest/Playwright automated tests for `frontend`.

---

## 3. Cross-Reference to `17-defect-register.md`

| Register ID | Current Status in `17-defect-register.md` | Stage 1 Verification & Mapping |
| --- | --- | --- |
| `EMUMS-BUG-0001` | **OPEN** | Confirmed open → mapped to **H-01** & **H-02** (`NEEDS_HUMAN_APPROVAL`) |
| `EMUMS-BUG-0002` | **OPEN** | Confirmed open (only `admission-ci.yml` exists) → mapped to **H-07** (`NEEDS_HUMAN_APPROVAL`) |
| `EMUMS-BUG-0003` | **OPEN** | Confirmed open (`safeDecrypt` masks undecryptable rows safely in `AuthController` & `AuthDirectoryQueryService`) |
| `EMUMS-BUG-0004` | **OPEN** | Confirmed open (no `jacoco` in `pom.xml`, no Playwright/Vitest in `frontend/package.json`) → mapped to **H-07** |
| `EMUMS-BUG-0005` | **CLOSED** | Verified clean (`0` duplicate YAML keys across all 7 files) |
| `EMUMS-BUG-0006` | **CLOSED** | Verified clean (`V40:108` uses `assignment_status`; `:5050` healthy) |
| `EMUMS-BUG-0007` | **CLOSED** | Verified clean (`frontend/src/shared/api.ts:94-102` preserves `Blob`/`ArrayBuffer`/`Uint8Array`) |
| `EMUMS-BUG-0008` | **CLOSED** | `DepartmentsPage` verified synced; **`ApprovalWorkflowsPage` `tab` & `filterType` remain unsynced with `uq.rows`** → reopened as **QA-07** (`SAFE_AUTO_FIX`) |
| `QA-01` | **CLOSED** | Verified clean (`JdbcUnifiedQueryBuilder.escapeLike` + `ESCAPE '\'` across all 6 services) |
| `QA-02` | **CLOSED** | Verified clean (`run-qa-baseline.sh` filter passes `api-gateway` `2/2`) |
