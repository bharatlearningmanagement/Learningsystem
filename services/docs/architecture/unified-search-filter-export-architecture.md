# EMUMS Unified Search, Advanced Filtering, Date Range, Saved Filters & Export Architecture

## 1. Non-Negotiable Architectural Rule

`SEARCH + FIELD FILTERS + DATE RANGE + EXPORT` operate as **one integrated feature**. Every listing, record count, pagination request, sort, and CSV/XLSX/PDF export uses the same authoritative query contract (`emums-query-common`), validation pipeline (`UnifiedQueryValidator`), parameterized SQL/evaluator (`JdbcUnifiedQueryBuilder` / `InMemoryUnifiedQueryEvaluator`), tenant/role scope enforcement, and `REPEATABLE_READ` snapshot consistency with SHA-256 `queryDigest`.

- **Zero new microservices created** — each microservice owns its own domain queries and PostgreSQL data (no cross-service DB joins).
- **Zero third-party runtime dependencies in `emums-query-common`** — avoids Spring Boot 4.1.2 / 4.2.1 and Java 17 / 21 conflicts and external CVE exposure (no Apache POI).
- **Pure-JDK formula-injection-safe exporters** — `SpreadsheetSanitizer` prefixes `=`, `+`, `-`, `@`, `\t`, `\r` with `'`; UTF-8 BOM RFC 4180 CSV; pure-JDK OOXML `.xlsx` (Data + Export Audit sheets, typed numeric cells); pure-JDK landscape A4 PDF 1.4 tabular report.

---

## 2. Shared Library (`services/emums-query-common`)

- **Config:** `QueryFrameworkSettings`
- **DTOs:** `UnifiedQueryRequest`, `SearchCondition`, `FilterCondition`, `DateRangeCondition`, `PaginationCondition`, `SortCondition`, `UnifiedQueryResponse`, `CountResponse`, `ExportRequest`, `ExportJobView`, `FilterOperator`, `FilterDataType`, `LogicalOperator`, `DateRangePreset`, `SortDirection`, `ExportFormat`, `ExportScope`
- **Metadata:** `FieldMetadata`, `DropdownSource`, `ResourceQuerySchema`, `ResolvedFilterMetadataResponse`
- **Validation:** `UnifiedQueryValidator`, `ValidatedQuery`, `ValidatedFilter`, `ValidatedDateRange`, `ValidatedExport`, `QueryValidationException`
  - Enforces field allowlists, role visibility, operator/data-type compatibility, `BETWEEN` / `IN`, date-only `EQUALS` on `DATE_TIME`, relative presets (`TODAY`, `YESTERDAY`, `LAST_7_DAYS`, `LAST_30_DAYS`, `THIS_MONTH`, `LAST_MONTH`, `THIS_YEAR`, `CUSTOM`) in caller `ZoneId`, `OR` combinator gating, sort allowlists, SHA-256 `queryDigest`, and export permissions/columns/`ALL_AUTHORISED`/`SELECTED`.
- **Execution:** `JdbcUnifiedQueryBuilder` (parameterized SQL, LIKE wildcard escaping, deterministic PK tie-breaker) and `InMemoryUnifiedQueryEvaluator` (for AES-256-GCM encrypted `auth_db.users`).
- **Exporters:** `SpreadsheetSanitizer`, `CsvExportWriter`, `XlsxExportWriter`, `PdfExportWriter`, `ExportResult`.

---

## 3. Backend Microservice Coverage (42 Resources)

| Service | Port | Migration | Storage Reused | Resources Covered |
| --- | --- | --- | --- | --- |
| `admission-management` | `8084` | `V2__unified_query_export_and_audit.sql` | `AdmissionDocumentStorageService` (MinIO / FS) | `admissions` (joined `admission_application` + `admission_applicant`) |
| `role-management` | `8083` | `V7__unified_query_export_and_audit.sql` | `RoleExportStorageService` | `users`, `departments`, `roles`, `permissions`, `role-mappings`, `approvals` |
| `auth-service` | `8081` | `V7__export_audit_logs.sql` | In-memory decrypted export + audit table | `/auth/admin/users`, `/auth/students` |
| `exam-management` | `5050` | `V40__saved_filters_export_jobs_and_indexes.sql` | `EvidenceStorageService` (MinIO / FS) | 33 resources: `exams`, `exam-assignments`, `exam-submitted-attempts`, `exam-audit-logs`, `candidate-exams`, `candidate-attempts`, `platform-tenants`, `platform-audit-logs`, `universities`, `university-audits`, `academic-programme-types`, `academic-degrees`, `academic-programmes`, `academic-specialisations`, `academic-programme-offerings`, `academic-structures`, `academic-sessions`, `academic-subjects`, `academic-programme-subject-mappings`, `student-enrolments`, `assessment-schemes`, `question-bank-versions`, `question-paper-blueprints`, `academic-approvals`, `proctoring-incidents`, `proctoring-monitoring-sessions`, `proctoring-admit-cards`, `proctoring-room-inspections`, `proctoring-recordings`, `proctoring-screenshots`, `proctoring-activity-detections`, `legacy-enrollments-me`, `legacy-enrollments-pending` |

**Centralized Cross-Cutting Endpoints (`exam-management` via `api-gateway`):**
- Saved Filter Presets: `/api/v1/saved-filters` (CRUD, default preset, owner-only mutation, role-aware sharing)
- Async Export Jobs: `/api/v1/exports/jobs/{jobId}` and `/download`

**Standard Endpoints per Resource:**
- `GET {base}/metadata`
- `POST {base}/query`
- `POST {base}/count`
- `POST {base}/exports` (sync download or `202 Accepted` async job)
- `GET {base}/exports/jobs/{jobId}` & `/download`

---

## 4. Frontend Reusable Components (`services/frontend/src/shared/query/`)

- `types.ts` — full TypeScript mirror of `emums-query-common` DTOs & labels.
- `useUnifiedQuery.ts` — `sessionStorage` state persistence per `(userId, activeUniversityId, pageKey)`, tenant-change auto-reset, metadata loading & unauthorized/stale field pruning, debounced search, page reset on filter change, saved preset CRUD + default preset auto-apply, sync Blob & async `202` polling export downloads, selection helpers.
- `DependentDropdownSelect.tsx` — cascading dropdown fetching authoritative `/api/v1/...` options and auto-clearing incompatible children.
- `UnifiedFilterToolbar.tsx` — Global Search, collapsible multi-condition Advanced Filter Builder (`AND`/`OR`), independent Date Range picker with presets, Sort field + direction toggle, Saved Filter Presets menu/dialog, Export menu (`CSV`/`XLSX`/`PDF`, scopes `ALL_FILTERED`/`CURRENT_PAGE`/`SELECTED`/`ALL_AUTHORISED`, column picker), Clear All, Refresh, active filter chips, and filtered count badge.

### Integrated Frontend Listing Pages
1. [AdmissionsPage.tsx](file:///Users/vivekksrivastava/Learningsystem/services/frontend/src/modules/common/AdmissionsPage.tsx) — `/v1/admissions` with `All` / `Pending My Action` quick toggle, row selection, server pagination.
2. [DepartmentsPage.tsx](file:///Users/vivekksrivastava/Learningsystem/services/frontend/src/modules/common/DepartmentsPage.tsx) — `/v1/departments` with row selection, server pagination, detail tabs preserved.
3. [UserManagementPage.tsx](file:///Users/vivekksrivastava/Learningsystem/services/frontend/src/modules/common/UserManagementPage.tsx) — `/v1/users` unified profiles tab alongside decrypted Auth Assignments tab (`Unavailable (<id>)` fallback preserved).
4. [TenantRbacPage.tsx](file:///Users/vivekksrivastava/Learningsystem/services/frontend/src/modules/common/TenantRbacPage.tsx) — all 3 tabs: `/v1/tenant/roles`, `/v1/tenant/permissions`, `/v1/tenant/assignments`.
5. [PlatformAdminPage.tsx](file:///Users/vivekksrivastava/Learningsystem/services/frontend/src/modules/common/PlatformAdminPage.tsx) — Tab 0 `/v1/platform/tenants` and Tab 2 `/v1/platform/audit-logs`.
6. [ApprovalWorkflowsPage.tsx](file:///Users/vivekksrivastava/Learningsystem/services/frontend/src/modules/common/ApprovalWorkflowsPage.tsx) — `/v1/academic/approvals` toolbar integrated alongside workflow inbox tabs.

*(All other backend resources have full `/metadata`, `/query`, `/count`, `/exports` endpoints ready for progressive frontend page wiring using the same `useUnifiedQuery` + `UnifiedFilterToolbar` pattern.)*

---

## 5. Verified Build & Test Results

| Module | Command | Result |
| --- | --- | --- |
| `emums-query-common` | `mvnw test install` | **PASS (5/5 tests)** |
| `admission-management` | `mvnw test` | **PASS (15/15 tests)** |
| `role-management` | `mvnw test` | **PASS (24/24 tests)** |
| `auth-service` | `sh mvnw test` | **PASS (10/10 tests)** |
| `api-gateway` | `sh mvnw test` | **PASS (2/2 tests)** |
| `exam-management` | `mvnw -Dtest='!*IntegrationTest,*Test' test` | **PASS (71/71 tests)** |
| `frontend` | `npm run build` (`tsc -b && vite build`) | **PASS (0 errors, built in 283ms)** |

*Critical Acceptance Test (`ExamUnifiedQueryAndSavedFilterTest`):* Verified `Search="Semester" + University + Programme="B.Sc." + Status="APPROVED" + DateRange=2026-12-01..2026-12-30` produces identical SQL, SHA-256 `queryDigest`, and matching dataset across `COUNT == LISTING == ALL_FILTERED EXPORT`, plus saved-filter ownership enforcement and unknown-field rejection.

---

## 6. Remaining Operational Items

1. **Restart live backend JVMs** (`api-gateway`, `auth-service`, `role-management`, `admission-management`, `exam-management`) so newly built routes and Flyway migrations (`V2`, `V7`, `V40`) take effect in the running environment.
2. **Legacy Encrypted Auth Rows:** 4 rows in `auth_db.users` (`c74afef4...`, `99b89a04...`, `a1000ac1...`, `da3f5ff9...`) have ciphertext that cannot be decrypted with the active key. They were intentionally preserved (not deleted) and display cleanly as `Unavailable (<short-id>...)` instead of leaking raw Base64.
3. **Remaining Frontend Screens:** Backend endpoints already exist for the remaining academic, question bank, blueprint, student enrolment, exam dashboard/results, and proctoring screens; wiring `UnifiedFilterToolbar` into those remaining React screens can be done incrementally with zero backend changes.
