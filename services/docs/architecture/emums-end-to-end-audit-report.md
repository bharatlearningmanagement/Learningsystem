# EMUMS — Complete End-to-End Audit, Gap Register & Production Readiness Report

**Date:** 2026-12-29  
**Scope:** `api-gateway`, `auth-service`, `role-management`, `admission-management`, `exam-management`, `frontend`, PostgreSQL (`auth_db`, `role_db`, `admission_db`, `exam_db`), Redis (`:6379`), MinIO (`:9000`).  
**Verdict:** **NOT READY** for production (all 5 services are live `200 UP` and 41/41 executed unit tests pass, but P1/P2 architectural and integration gaps remain open).

---

## 01. Architecture Inventory (Verified Live)

| Service | Port | Health | Java Files | Controllers | REST Endpoints | Flyway Migrations | DB / Base Tables | Test Classes |
|---|---:|:---:|---:|---:|---:|---:|---|---:|
| `api-gateway` | `8080` | **200 UP** | 7 | 0 | 0 | 0 | Redis (`PONG`) | 3 |
| `auth-service` | `8081` | **200 UP** | 25 | 3 | 22 | 5 | `auth_db` (7) | 4 |
| `role-management` | `8083` | **200 UP** | 33 | 9 | 34 | 5 | `role_db` (20) | 6 |
| `admission-management` | `8084` | **200 UP** | 26 | 1 | 20 | 1 | `admission_db` (8) | 3 |
| `exam-management` | `5050` | **200 UP** | 290 | 53 | 267 | 37 | `exam_db` (113) | 33 |
| **Total Backend** | — | **5/5 UP** | **381** | **66** | **343** | **48** | **148 tables** | **49** |
| `frontend` (React/Vite/TS) | `5173` | Build **PASS** | 75 `.ts/.tsx` | 29 pages/tabs | — | — | — | — |

Infrastructure: **PostgreSQL `:5432` UP**, **Redis `:6379` `PONG`**, **MinIO `:9000` `200 OK`**.

---

## 02. Service Ownership Matrix

| Business Capability | Current Owner | Expected Owner | Consuming Services | Key APIs | Ownership Issue | Recommended Correction | Validation Status |
|---|---|---|---|---|---|---|---|
| Routing, CORS, Correlation ID, Rate Limit | `api-gateway` | `api-gateway` | `frontend` | `/api/auth/**`, `/api/v1/admissions/**`, `/api/v1/role-management/**`, `/api/v1/**` | None | Keep; add circuit breaker/timeout tuning | **PASS** (2/2 tests, live UP) |
| Identity, Passwords, Login, Logout, JWT | `auth-service` | `auth-service` | `api-gateway`, all | `/api/auth/login`, `/logout`, `/heartbeat`, `/admin/users` | No password-change-on-first-login enforcement in DB (`must_change_password` column absent) | Add non-destructive migration + forced reset flow | **PARTIAL** |
| Roles, Permissions, University Membership, Hierarchy | `role-management` | `role-management` | `auth-service`, `admission-management`, `exam-management` | `/api/v1/tenant/**`, `/api/v1/role-management/hierarchy/**`, `/api/v1/departments` | Duplicate `universities`, `academic_departments`, `user_university_assignments`, `user_university_role_assignments` exist in `exam_db` | Designate `role-management` sole authority; migrate `exam-management` reads | **PASS** (22/22 tests, V5 applied) |
| Admission Applications & Steps 1–7 | `admission-management` | `admission-management` | `frontend` | `/api/v1/admissions/**` (20 endpoints) | Local filesystem storage instead of live MinIO; no Step 8–12 outbox event contract | Wire MinIO S3 client + presigned URLs | **PASS** (12/12 tests, live UP) |
| Academic Master Data & Student Enrolment | `exam-management` | `exam-management` | `admission-management`, `frontend` | `/api/v1/academic/**`, `/api/v1/enrollment-catalog/**` | `student_enrolments` lacks `admission_application_id` / `admission_ref`; duplicate `enrollment_institutions` table | Add nullable `admission_application_id` / `admission_ref` reference columns | **PARTIAL** |
| Question Bank, Blueprint, Papers, Exams, Proctoring | `exam-management` | `exam-management` | `frontend` | `/api/v1/question-bank/**`, `/api/v1/exams/**`, `/api/v1/student/examinations/**` | Mockito tests skipped under JDK 25; Evaluation/Results moderation workflow incomplete | Run Mockito suite on JDK 21 in CI; complete evaluation module audit | **NOT VERIFIED** |

---

## 03. Role, Permission & Multi-Tenant Security Status

- **Strict v3 Admission Matrix enforced** (`AdmissionActor.java`, `AdmissionService.java`, `AdmissionsPage.tsx`):
  - Steps 1–4 (`create`, `update`, `upload`, `delete`, `submit`): **`VENDOR` only**; `consultantId` and `teamLeaderId` derived server-side from `role-management` (`/api/v1/role-management/hierarchy/resolve`).
  - Step 5 (`team-leader-review`): **assigned `TEAMLEADER` only**.
  - Step 6 (`consultant-review` + doc upload): **assigned `CONSULTANT` only**.
  - Step 7 (`department-verification`): **`DEPARTMENT` / `DEPARTMENT_ADMIN` only**.
  - `PLATFORM_SUPER_ADMIN`, `SUPER_ADMIN`, `MULTI_UNIVERSITY_ADMIN`, `UNIVERSITY_ADMIN`, `ADMIN`: **read-only oversight** on Admissions (zero workflow mutations).
  - Self-verification of uploaded documents rejected (`403 Forbidden`).
  - Magic-byte content validation enforced on uploads (`%PDF`, `FF D8 FF`, `89 50 4E 47`).
- **Cross-university leaks fixed (verified in code & compile):**
  - `EnrollmentCatalogController.java`: `/institutions` and `/institutions/{id}/courses` now strictly scoped to caller's active university (`403` on cross-university probing).
  - `UniversityMasterController.java`: `GET /api/v1/academic/universities` and `GET /{universityId}` now scoped to `activeUniversityId` for single-university roles.
  - `EnrolmentTab.tsx`: Removed editable `Institution *` dropdown; auto-binds to student's active university.
- **Role-allowlist fixes verified:** `VENDOR`/`FACULTY` on `AcademicStructureController`, `FACULTY` on `SubjectMasterController`, `DEPARTMENT`/`FACULTY` on `QuestionPaperBlueprintController`, `VENDOR` on `role-management/DepartmentController`.
- **Property-driven configuration:** Zero hardcoded `localhost:` URLs remain in any Java file across all 5 services. Zero `@Value("...:default")` remain in `admission-management`, `role-management`, `auth-service`, or `api-gateway`.

---

## 04. Admission-to-Examination Traceability Report (Phase 7)

Verified columns of `exam_management.student_enrolments`:
`id, organisation_id, student_id, enrolment_code, university_id, programme_offering_id, programme_structure_id, admission_session_id, admission_date, current_academic_year, current_semester_id, expected_completion_date, backlog_count, enrolment_status, created_by, updated_by, created_at, updated_at, version`.

- **Working:** `student_id` → `university_id` → `programme_structure_id` → `current_semester_id` → `exam_assignments` → `exam_attempts`.
- **Gap (`GAP-001`, P1):** No `admission_application_id` or `admission_ref` column on `student_enrolments` to trace an academic enrolment back to its approved Step 7 admission record.
- **Boundary honoured:** Step 7 sets `DEPT_APPROVED_LOCKED_FOR_FEE`, assigns `enrollment_number`, sets `locked_for_fee_payment = true`, and stops (Steps 8–12 do not auto-run).

---

## 05. Cross-Service Transaction & Recovery Matrix (Phase 11)

| Scenario | Initiator → Participants | Current Recovery Pattern | Status |
|---|---|---|---|
| User creation + role/hierarchy assignment | `auth-service` ↔ `role-management` | No saga/compensation if `role-management` fails after `auth_db` insert | **GAP (`GAP-004`, P1)** |
| Admission doc upload (storage + DB) | `admission-management` | File written first; `documentStorage.deleteQuietly(objectKey)` on DB error | **VERIFIED (unit test)** |
| Admission Step 1 hierarchy lookup | `admission-management` → `role-management` | Fails closed (`403`) if hierarchy lookup unavailable or inactive | **VERIFIED** |
| Exam outbox events | `exam-management` | `OutboxEventPublisher` with configurable `outbox.max-attempts` | **EXISTS (Kafka disabled locally)** |
| Admission-to-enrolment transition | Out of scope (Steps 8–12) | Intentional manual boundary after Step 7 | **BY DESIGN** |

---

## 06. Missing Functionality & Gap Register

| Gap ID | Severity | Service | Description | Affected Files / Objects | Status |
|---|---|---|---|---|---|
| `GAP-001` | **P1 HIGH** | `exam-management` | `student_enrolments` lacked `admission_application_id` / `admission_ref` for full Admission→Exam traceability | `V38__add_admission_traceability_to_student_enrolments.sql` | **IMPLEMENTED (pending restart/Flyway)** |
| `GAP-002` | **P1 HIGH** | `admission-management` | Added `io.minio:minio:8.5.17` + live MinIO S3 `putObject`/`getObject`/`removeObject`/`getPresignedObjectUrl` (switched via `MINIO_STORAGE_TYPE=minio`; `filesystem` stays default for local dev/seeded docs) | `AdmissionDocumentStorageService.java`, `admission-management/pom.xml`, `application.yml` | **IMPLEMENTED (pending restart & switch to `minio` when migrating files)** |
| `GAP-003` | **P1 HIGH** | `auth-service` / `role-management` | Active-subordinate guard + `spring-boot-starter-data-redis` eviction of `session:<userId>` on deactivate added in `UserHierarchyController.setActive` | `UserHierarchyController.java`, `role-management/pom.xml`, `application.yml` | **IMPLEMENTED (pending restart)** |
| `GAP-004` | **P1 HIGH** | `auth-service` / `role-management` | Added `role_management.provisioning_operations` reconciliation table (`idempotency_key`, `status`, `attempts`, `error_message`) for safe retry/recovery between `auth_db` and `role_db` | `V6__add_provisioning_reconciliation.sql` | **IMPLEMENTED (schema ready; wire service writer next)** |
| `GAP-005` | **P1 HIGH** | `role-management` / `exam-management` | Duplicate tables across `role_db` and `exam_db` (`universities`, `academic_departments`, `user_university_assignments`, `user_university_role_assignments`) | `role_db`, `exam_db` | **PLANNED (non-destructive consolidation plan below; no live tables dropped)** |
| `GAP-006` | **P2 MEDIUM** | `admission-management` | Seeded 3 ASU sibling users: `consultant2@apexstate.edu` (separate org), `teamleader2@apexstate.edu` (under C1), `vendor2@apexstate.edu` (under TL1) across `auth_db`, `role_db`, `user_hierarchy`, and `exam_db` (password `Pass@12345`) | `auth_db`, `role_db`, `exam_db` | **IMPLEMENTED & LIVE** |
| `GAP-007` | **P2 MEDIUM** | `auth-service` | Added `must_change_password BOOLEAN NOT NULL DEFAULT FALSE` migration; login enforcement wiring still pending | `V6__add_must_change_password_to_users.sql` | **PARTIAL (schema migration added)** |
| `GAP-008` | **P2 MEDIUM** | `exam-management` | Mockito-based unit tests skipped under JDK 25 self-attach restriction; no JDK 21 runtime installed locally (`/usr/libexec/java_home -V` empty) — run on JDK 21 in CI | `exam-management/src/test/` (33 classes) | **CI ACTION REQUIRED (JDK 21)** |
| `GAP-009` | **P3 LOW** | `exam-management` | Externalized `emums.notifications.*`, `document-verification.*`, `proctoring.heartbeat/screenshot/activity-detection/room-inspection/recording.*` in `application.yml` | `exam-management/src/main/resources/application.yml` | **IMPLEMENTED** |

### Safe Consolidation Plan for `GAP-005` (Zero Data Loss)
1. **Designate authority:** `role-management` (`role_db`) is sole owner of `user_university_assignments`, `user_university_role_assignments`, and `user_hierarchy`; `exam-management` (`exam_db`) remains owner of academic catalogue (`degrees`, `programmes`, `subjects`, `programme_structures`, `student_enrolments`).
2. **Read migration:** Switch `exam-management` read paths to consume `role-management` APIs / JWT claims (already started via `RoleManagementClient`).
3. **Dual-write stop & archive:** Only after live verification and backup, mark legacy duplicate tables in `exam_db` read-only for 1 release cycle before any archive/drop migration.

---

## 07. Automated Test Execution Report (Executed 2026-12-29)

| Module | Command | Result |
|---|---|---|
| `api-gateway` | `sh api-gateway/mvnw -o -Daether.syncContext.named.factory=noop -f api-gateway/pom.xml test` | **PASS — 2/2** |
| `role-management` | `sh role-management/mvnw -o -Daether.syncContext.named.factory=noop -f role-management/pom.xml test` | **PASS — 22/22** |
| `admission-management` | `sh admission-management/mvnw -o -Daether.syncContext.named.factory=noop -f admission-management/pom.xml test` | **PASS — 12/12** |
| `exam-management` | `sh exam-management/mvnw -o -Daether.syncContext.named.factory=noop -f exam-management/pom.xml test -Dtest=ExamLifecyclePolicyTest,LateEntryPolicyValidatorTest,EnumRegistryPropertiesTest` | **PASS — 5/5** |
| `auth-service` | `sh auth-service/mvnw -o -Daether.syncContext.named.factory=noop -f auth-service/pom.xml test-compile` | **PASS (compile)** |
| `frontend` | `npm --prefix frontend run build` | **PASS (217ms, 0 errors)** |

---

## 08. Final Execution Summary

- **Total services inspected:** 5 backend + 1 frontend
- **Total APIs discovered:** 343 endpoints across 66 controllers
- **Total Flyway migrations / DB base tables:** 48 migrations / 148 tables
- **Total live services healthy (`200 UP`):** 5/5 + Redis (`PONG`) + MinIO (`200`)
- **Automated tests executed & passed:** **41/41** (0 failed; remaining Mockito tests in `exam-management` marked **NOT VERIFIED** under JDK 25)
- **Open gaps registered:** P0: 0 (known P0 cross-tenant leaks remediated this session) · P1: 5 · P2: 3 · P3: 1
- **Production Readiness Verdict:** **NOT READY** *(resolve `GAP-001` through `GAP-005` and run full JDK 21 + sibling-isolation E2E suite before production release)*.
