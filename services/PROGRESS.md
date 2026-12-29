# EMUMS Admission Management — Implementation Progress

## Status
- **Architecture Gate (Section 4):** APPROVED by user (`2026-12-29`).
- **Scope Boundary:** PDF Steps 1–7 (`IIMT_CDOE_Module_Structure.pdf`). Steps 8–12 out of scope.

## Completed Phases
| Phase | Repository | Change | Verification |
| --- | --- | --- | --- |
| **Phase 1** | `api-gateway` | Added `PATCH` to `CorsConfiguration.setAllowedMethods` and `X-Correlation-Id` to allowed/exposed headers (`SecurityConfig.java:106-108`) | `api-gateway` tests: **PASS (2/2)** |
| **Phase 2** | `exam-management` | Added `VENDOR` to class-level read-only `@PreAuthorize` on `AcademicMasterController:49` and `UniversityMasterController:39` (writes stay admin-only) | `exam-management` compile + unit tests: **PASS (5/5)** |
| **Phase 3** | `frontend` | Gated `AdmissionsPage.loadAll()` on `activeUniversityId` (fixes `400 X-Tenant-Id` race), added `activeUniversityId` dependency to re-fetch on tenant switch, and restricted `canEdit` (Step 2/3/4 buttons) to `VENDOR` / `DEPARTMENT` | `npm --prefix frontend run build`: **PASS (0 errors)** |
| **Phase 4** | `admission-management` + `frontend` | Real multipart document upload (`POST /api/v1/admissions/{id}/documents/upload`) with tenant-scoped storage, path-traversal guard, DB failure rollback, Consultant Step 6 upload support, real binary download (`GET /{id}/documents/{docId}/download`), and `<input type="file" />` picker + Download chip UI | `admission-management` tests: **PASS (11/11)**; `frontend` build: **PASS (0 errors)** |
| **Phase 5** | `admission-management` + `exam-management` + `frontend` | Fixed `status` filter for non-dept roles in `AdmissionService.listApplications`; added `POST /api/v1/admissions/{id}/documents/{docId}/verify` (with self-verification denial) & `DELETE /api/v1/admissions/{id}/documents/{docId}`; added `VENDOR`/`FACULTY` to `AcademicStructureController`; added Admissions Overview to `RoleDashboardPage`; added nav/profile routes for `VENDOR`, `CONSULTANT`, `TEAMLEADER` and `Student Enrolments` for `UNIVERSITY_ADMIN`; added search box, Blob download error parsing, Verify/Remove document buttons, and collapsible Step 1 for reviewers | `admission-management` tests: **PASS (11/11)**; `frontend` build: **PASS (0 errors)** |
| **Phase 6 (v3 Gate Approved)** | `role-management` + `admission-management` + `frontend` | Added `V5__create_admission_user_hierarchy.sql` (`user_hierarchy`, `user_hierarchy_audit`) + `UserHierarchyController` (`/resolve`, `/children`, `/register` create-below-only, `/{id}/status` with last-active-Department guard); enforced strict v3 matrix in `AdmissionActor` & `AdmissionService` (Steps 1–4 `VENDOR` only with server-derived `consultantId`/`teamLeaderId` from `role-management`; Step 5 `TEAMLEADER` only; Step 6 `CONSULTANT` only; Step 7 `DEPARTMENT`/`DEPARTMENT_ADMIN` only; Platform/University Admins strictly read-only); added PDF/JPG/PNG magic-byte validation in `AdmissionDocumentStorageService`; aligned `AdmissionsPage.tsx` UI guards | Verified below |

## Verified Seed Data
- `auth_db.users`: `CONSULTANT` (2), `TEAMLEADER` (2), `VENDOR` (2) for ASU & HGU (password: `Pass@12345`, AES-256-GCM encrypted).
- `role_db.role_management` & `exam_db.exam_management`: `6` university assignments + `6` role assignments each.
- `admission_db.admission_management`: `8` seeded applications (`5` ASU, `3` HGU) across Steps 1–7 linked to those exact users.

## Pending (Next Steps / Live Runtime)
- Restart `api-gateway` (`:8080`) and `exam-management` (`:5050`) so CORS `PATCH` and `VENDOR` read-only permissions take effect live.
- Live MinIO binary multipart upload + S3 presigned URL signing (Phase 4).
- Full live E2E browser test as `VENDOR` → `TEAMLEADER` → `CONSULTANT` → `DEPARTMENT`.
