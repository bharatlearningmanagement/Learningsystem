# 16 — Performance Testing Report

- **Actual build/test timings recorded:** `emums-query-common` 1.6s, `auth-service` 2.5s, `role-management` 2.3s, `admission-management` 3.8s, `exam-management` unit suite 2.9s, `api-gateway` 2.0s, `frontend` production build 0.3s.
- Composite B-tree indexes added in `V2`, `V7`, and `V40` for unified query performance.
- Load/concurrency stress benchmarks (k6/JMeter): `NOT_EXECUTED` (no fabricated numbers reported).
