# 18 — Bug Fix Summary

- **`EMUMS-BUG-0005` (CLOSED):** Merged `emums.query` under existing `emums:` in `exam-management/src/main/resources/application.yml`.
- **`EMUMS-BUG-0006` (CLOSED):** Updated `V40__saved_filters_export_jobs_and_indexes.sql` line 107 from `status` to `assignment_status`.
- **`EMUMS-BUG-0007` (CLOSED):** Skipped `Blob`, `ArrayBuffer`, and `Uint8Array` in `frontend/src/shared/api.ts` display sanitizer.
- **`EMUMS-BUG-0008` (CLOSED):** Switched `ApprovalWorkflowsPage` to render `uq.rows` and routed `DepartmentsPage` quick dropdown through `uq.upsertQuickFilter`; removed raw UUID columns from default `AdmissionQuerySchemaRegistry` exports.
