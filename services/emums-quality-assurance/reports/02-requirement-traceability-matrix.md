# 02 — Requirement Traceability Matrix

| Req ID | Description | Module | Workflow | API | Test Case | Status | Defect / Fix |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `EMUMS-REQ-001` | Unauthenticated requests blocked with HTTP 401 | `api-gateway` | `EMUMS-WF-001` | `EMUMS-API-001` | `EMUMS-TC-001` | **PASS** | — |
| `EMUMS-REQ-002` | Invalid JWT tokens rejected with HTTP 401 | `api-gateway` | `EMUMS-WF-001` | `EMUMS-API-002` | `EMUMS-TC-002` | **PASS** | — |
| `EMUMS-REQ-003` | Authentication, token & encrypted directory | `auth-service` | `EMUMS-WF-001` | `EMUMS-API-003` | `EMUMS-TC-003` | **PASS** | `EMUMS-BUG-0003` (legacy rows masked) |
| `EMUMS-REQ-004` | RBAC, departments, role assignments & profiles | `role-management` | `EMUMS-WF-002` | `EMUMS-API-004` | `EMUMS-TC-004` | **PASS** | — |
| `EMUMS-REQ-005` | Admissions Steps 1–7 workflow & document storage | `admission-management` | `EMUMS-WF-003` | `EMUMS-API-005` | `EMUMS-TC-005` | **PASS** | — |
| `EMUMS-REQ-006` | Exams, blueprints, question bank & submission | `exam-management` | `EMUMS-WF-004` | `EMUMS-API-006` | `EMUMS-TC-006` | **PASS** | `EMUMS-BUG-0005`, `EMUMS-BUG-0006` (CLOSED) |
| `EMUMS-REQ-007` | Proctoring, evidence integrity & activity alerts | `exam-management` | `EMUMS-WF-005` | `EMUMS-API-007` | `EMUMS-TC-007` | **PASS** (unit) | Full live media E2E `NOT_EXECUTED` |
| `EMUMS-REQ-008` | Unified Search + Filters + Date Range + Export | All + `frontend` | `EMUMS-WF-006` | `EMUMS-API-008` | `EMUMS-TC-008` | **PASS** | `EMUMS-BUG-0007`, `EMUMS-BUG-0008` (CLOSED) |
| `EMUMS-REQ-009` | Cross-service multi-tenant isolation (`UNIVERSITY_A` vs `B`) | All | `EMUMS-WF-007` | `EMUMS-API-009` | `EMUMS-TC-009` | **PASS** (unit) | Live 2-tenant E2E `NOT_EXECUTED` |
| `EMUMS-REQ-010` | Browser E2E Playwright journeys across all roles | `frontend` | `EMUMS-WF-008` | — | `EMUMS-TC-010` | **NOT_EXECUTED** | `EMUMS-BUG-0004` |
| `EMUMS-REQ-011` | Production secret externalization (no default passwords) | All | — | — | `EMUMS-TC-011` | **FAIL** | `EMUMS-BUG-0001` |
| `EMUMS-REQ-012` | CI/CD pipelines across all 7 modules | Repo | — | — | `EMUMS-TC-012` | **FAIL** | `EMUMS-BUG-0002` |
