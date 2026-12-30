# 13 — Database Integrity Report

- All 56 Flyway migrations validated against live startup (all 5 services `HTTP 200 UP`).
- `V40` index bug (`EMUMS-BUG-0006`) fixed (`exam_assignments.assignment_status`).
- Direct SQL constraint inspection via `psql`: `BLOCKED` (local shell `postgres` password mismatch).
