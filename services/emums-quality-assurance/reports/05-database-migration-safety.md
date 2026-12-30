# 05 — Database Migration Safety

- Total Flyway migrations discovered: **56** (`admission-management`: 2, `auth-service`: 7, `role-management`: 7, `exam-management`: 40).
- **Confirmed & Resolved Defect (`EMUMS-BUG-0006`):** `V40__saved_filters_export_jobs_and_indexes.sql` referenced `exam_assignments.status` instead of `exam_assignments.assignment_status`. Fixed and verified — `exam-management` starts cleanly (`HTTP 200 UP`).
- **Rule compliance:** No previously applied migrations rewritten; no destructive `DROP TABLE` / `DELETE` executed.
- **Live PostgreSQL direct psql check:** `BLOCKED` (local shell `postgres` password did not match env default).
