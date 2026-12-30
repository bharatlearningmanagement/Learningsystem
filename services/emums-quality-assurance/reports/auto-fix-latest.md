# EMUMS Autonomous Remediation & Verification Report (Stage 2)

- **Run Timestamp (UTC):** `2026-12-30T13:33:00Z`
- **Repository Root:** `/Users/vivekksrivastava/Learningsystem/services`
- **Input Handoff:** `emums-quality-assurance/reports/auto-review-latest.md`
- **Scope Executed:** `SAFE_AUTO_FIX` items only (`QA-06`, `QA-07`, `QA-08`, `QA-09`, `QA-10`). All `NEEDS_HUMAN_APPROVAL` items left completely untouched.

---

## 1. Implemented Fixes (`SAFE_AUTO_FIX`)

### `QA-06` — Async Export Job Polling 404 Across All 12 `exam-management` Frontend Pages
- **Root Cause:** `useUnifiedQuery.ts` defaults `exportJobBase` to `${opts.endpointBase}/exports/jobs`, while `exam-management` exposes async export job polling/downloads only at `/api/v1/exports/jobs/{jobId}` (`ExamExportController`).
- **Fix Applied:** Added `exportJobBase: "/v1/exports/jobs"` to all 12 `exam-management` pages' `useUnifiedQuery` configurations (14 hooks total, conditionally when `tab !== "departments"` in `AcademicMastersPage.tsx`):
  - `frontend/src/modules/common/ExamManagementDashboard.tsx`
  - `frontend/src/modules/common/ExamAssignmentDashboard.tsx`
  - `frontend/src/modules/common/AssessmentSchemesPage.tsx`
  - `frontend/src/modules/common/SubjectsPage.tsx` (`subjectsUq`, `mappingsUq`)
  - `frontend/src/modules/common/UniversityMasterPage.tsx`
  - `frontend/src/modules/common/QuestionBankPage.tsx`
  - `frontend/src/modules/common/AcademicStructurePage.tsx`
  - `frontend/src/modules/common/StudentEnrolmentsPage.tsx`
  - `frontend/src/modules/common/AcademicMastersPage.tsx` (`tab !== "departments" ? "/v1/exports/jobs" : undefined`)
  - `frontend/src/modules/common/ApprovalWorkflowsPage.tsx`
  - `frontend/src/modules/common/PlatformAdminPage.tsx` (`tenantsUq`, `auditsUq`)
  - `frontend/src/modules/common/QuestionPaperBlueprintPage.tsx`
- **Regression Test Added:** `frontend/tests/qa-remediation.test.ts` (verifies all 12 files / 14 `exam-management` `useUnifiedQuery` calls resolve `exportJobBase` to `"/v1/exports/jobs"` and `AcademicMastersPage.tsx` excludes `"departments"`).

### `QA-07` — `ApprovalWorkflowsPage` Inbox Tabs & `Module / Type` Filter Synced with Unified Query
- **Root Cause:** Switching Inbox `<Tabs>` or changing the `Module / Type` dropdown only updated local state / legacy counter fetch, leaving `uq.rows` unfiltered.
- **Fix Applied:**
  - Added pure filter reconciliation helpers in `frontend/src/modules/common/approvalWorkflowFilters.ts` (`syncApprovalTabFilters`, `inferTabFromFilters`) mapping `"approvals"` (`status IN ["PENDING", "IN_REVIEW"]`), `"submissions"` (`submittedBy EQUALS currentUserId` when non-null), `"returned"` (`status EQUALS "RETURNED"`), and `"history"` (`status IN ["APPROVED", "REJECTED"]`) while preserving `entityType` and unrelated user filters.
  - Updated `frontend/src/modules/common/ApprovalWorkflowsPage.tsx` to sync initial tab state, `<Tabs onChange>`, `Module / Type` `onChange` (`uq.upsertQuickFilter("entityType", "EQUALS", nextType)`), `UnifiedFilterToolbar` `onApplyFilters`, and `onClearAll` cleanly without disturbing the legacy counter cards.
- **Regression Test Added:** `frontend/tests/qa-remediation.test.ts` (`syncApprovalTabFilters` and `inferTabFromFilters` across all 4 tabs, `entityType` preservation, and null `currentUserId` handling).

### `QA-08` — `tenantAccess.requireUniversityMatch(...)` on `DepartmentController` Mutations & `ExamUnifiedQueryController` University Audit Endpoints
- **Fix Applied:**
  - `role-management/src/main/java/com/lms/exam/role/controller/DepartmentController.java`: in `updateDepartment` and `departmentStatus`, loaded `existing = service.getDepartment(orgId, id)` and called `tenantAccess.requireUniversityMatch(existing.universityId())` before mutation, preserving `TenantAccessValidator` platform-admin/null semantics.
  - `exam-management/src/main/java/com/lms/exam/query/ExamUnifiedQueryController.java`: injected `TenantAccessValidator` and enforced `tenantAccess.requireUniversityMatch(universityId)` in `uniAuditQuery` and `uniAuditExport`.
- **Regression Tests Added:**
  - `role-management/src/test/java/com/lms/exam/role/controller/DepartmentControllerTenantIsolationTest.java` (2 tests)
  - `exam-management/src/test/java/com/lms/exam/query/ExamUnifiedQueryControllerTenantIsolationTest.java` (2 tests)

### `QA-09` — `auth-service` `JwtService` Shared `iss`/`aud` Verification & `UserProfileController` Active-User Filter
- **Fix Applied:**
  - `auth-service/src/main/java/com/lms/exam/auth/security/JwtService.java`: extracted `private Claims parseAndVerify(String token)` enforcing `issuer` and `audience` for `role`, `organisationId`, `userId`, and `sessionId`.
  - `auth-service/src/main/java/com/lms/exam/auth/controller/UserProfileController.java`: added `.filter(User::isActive)` in `me(...)` and `changePassword(...)` so inactive accounts receive HTTP `401`.
- **Regression Tests Added:**
  - `auth-service/src/test/java/com/lms/exam/auth/security/JwtServiceTest.java` (3 tests)
  - `auth-service/src/test/java/com/lms/exam/auth/controller/UserProfileControllerTest.java` (2 tests)

### `QA-10` — Eliminate Vite `INEFFECTIVE_DYNAMIC_IMPORT` Warnings & Split Lazy Route Chunks
- **Fix Applied:**
  - `frontend/src/app/App.tsx`: converted `ProfilePage`, `LmsPanelPage`, and management route page components from static imports to `React.lazy(...)` wrapped in `<Suspense fallback={null}>` via `withSuspense(...)` while keeping `ManagementShell`, `StudentShell`, `LoginPage`, and route guards eager.
- **Regression Verification:** `frontend/tests/qa-remediation.test.ts` plus `npm --prefix frontend run build` (`0` `INEFFECTIVE_DYNAMIC_IMPORT` warnings; main bundle reduced from `1,394.38 kB` to `783.29 kB`).

---

## 2. `NEEDS_HUMAN_APPROVAL` Items Left Untouched

None of the following items from `auto-review-latest.md` were modified:
- `H-01` — Hardcoded Jasypt ciphertext DB password in `auth-service/src/main/resources/application.yml` (`EMUMS-BUG-0001`)
- `H-02` — Committed plaintext default fallback secrets across 5 backend modules (`EMUMS-BUG-0001`)
- `H-03` — Broad `/auth/**` `permitAll()` in `auth-service` `SecurityConfig`
- `H-04` — Cross-tenant bypass in `admission-management` via unverified `X-Tenant-Id` & missing `iss`/`aud` validation
- `H-05` — Null `X-Tenant-Id` header behavior in `TenantAccessValidator` & query scopes
- `QA-03 / H-06` — Tracked `target/surefire-reports/` & Docker Testcontainers suites (`ExamManagementApplicationTests`, `FlywayUpgradeTests`)
- `QA-05` — OpenAPI / Swagger UI exposure in default profile
- `H-07` — Missing CI workflows for 6 modules & JaCoCo / Playwright/Vitest setup (`EMUMS-BUG-0002`, `EMUMS-BUG-0004`)

---

## 3. Post-Final-Edit Verification Results

All commands below were executed **after** the final edit:

| Target | Exact Command | Mode | Exit | Results / Counts |
| --- | --- | --- | --- | --- |
| `auth-service` | `mvn -f auth-service/pom.xml test -Dtest='!*IntegrationTest,*Test,*Tests' -Dsurefire.failIfNoSpecifiedTests=false` | `BypassSandbox: true` | `0` | **15 run, 0 failures, 0 errors, 0 skipped** (`JwtServiceTest`: 3, `UserProfileControllerTest`: 2, `DepartmentControllerTest`: 3, `DepartmentServiceTest`: 2, `CandidateGroupServiceTest`: 3, `AuthDirectoryQueryServiceTest`: 2) |
| `role-management` | `mvn -f role-management/pom.xml test -Dtest='!*IntegrationTest,*Test,*Tests' -Dsurefire.failIfNoSpecifiedTests=false` | `BypassSandbox: true` | `0` | **27 run, 0 failures, 0 errors, 0 skipped** (`DepartmentControllerTenantIsolationTest`: 2, `TenantAccessValidatorTest`: 3, `TenantContextSecurityTest`: 3, `EffectivePermissionResolverTest`: 3, `UniversityUserServiceTest`: 7, `DepartmentServiceLikeEscapeTest`: 1, `TenantRbacServiceTest`: 3, `RoleScopeLevelHierarchyTest`: 3, `RoleUnifiedQueryEngineTest`: 2) |
| `exam-management` | `mvn -f exam-management/pom.xml test -Dtest='!*IntegrationTest,!*ApplicationTests,!*FlywayUpgradeTests,*Test,*Tests' -Dsurefire.failIfNoSpecifiedTests=false` | `BypassSandbox: true` | `0` | **92 run, 0 failures, 0 errors, 0 skipped** (includes `ExamUnifiedQueryControllerTenantIsolationTest`: 2; excludes `*IntegrationTest`, `ExamManagementApplicationTests`, `FlywayUpgradeTests`) |
| `frontend` (QA unit checks) | `node --experimental-strip-types --test frontend/tests/qa-remediation.test.ts` | Sandboxed | `0` | **3 run, 3 pass, 0 fail, 0 skipped** (`QA-06`, `QA-07`, `QA-10`) |
| `frontend` (build) | `npm --prefix frontend run build` (`tsc -b && vite build`) | Sandboxed | `0` | `1162 modules transformed`, built in `321ms`; **0 `INEFFECTIVE_DYNAMIC_IMPORT` warnings**; `ProfilePage` chunk `5.30 kB` (`gzip 1.88 kB`), `LmsPanelPage` chunk `76.20 kB` (`gzip 17.12 kB`), `index` main chunk `783.29 kB` (`gzip 242.22 kB`, down from `1,394.38 kB`; 1 `>500 kB` chunk warning remains for vendor/shared bundle) |
| `frontend` (lint) | `npm --prefix frontend run lint` (`oxlint`) | `BypassSandbox: true` | `126` | Failed to execute: `sh: /Users/vivekksrivastava/Learningsystem/services/frontend/node_modules/.bin/oxlint: Permission denied` (left `node_modules` unmodified) |
