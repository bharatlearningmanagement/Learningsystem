# 01 — Application Module Inventory

**Commit:** `2a2253e` | **Date:** `2026-12-30`

| Service / Module | Main Java / UI Files | Controllers | Flyway Migrations | Test Classes | Responsibility | Live Status |
| --- | ---: | ---: | ---: | ---: | --- | --- |
| `emums-query-common` | 37 `.java` | 0 | 0 | 2 | Shared pure-JDK Unified Query, Validation, SQL/Evaluator & CSV/XLSX/PDF export library | Library |
| `api-gateway` | 7 `.java` | 0 | 0 | 3 | Central routing, CORS, JWT relay, security filter | `:8080` **UP** |
| `auth-service` | 26 `.java` | 3 | 7 | 5 | Authentication, JWT, credentials, AES-GCM PII, user directory | `:8081` **UP** |
| `role-management` | 38 `.java` | 9 | 7 | 7 | Roles, permissions, tenant assignments, departments, user profiles | `:8083` **UP** |
| `admission-management` | 29 `.java` | 1 | 2 | 4 | Steps 1–7 admission workflow, documents, verification, unified query | `:8084` **UP** |
| `exam-management` | 298 `.java` | 57 | 40 | 34 | Academic masters, exams, question bank, blueprints, approvals, proctoring, saved filters, exports | `:5050` **UP** |
| `frontend` | 64 `.tsx` / 20 `.ts` | — | — | 0 | React 19 + MUI v9 + Vite 8 multi-role portal (48 routes, 16 unified-query pages) | `:5173` **DOWN** |

**Totals:** 7 modules, 519 backend REST handler methods (`admission-management`: 26, `auth-service`: 30, `role-management`: 68, `exam-management`: 395), 48 frontend routes, 56 Flyway migrations, 55 Java test classes.
