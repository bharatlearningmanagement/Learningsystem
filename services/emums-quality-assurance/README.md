# EMUMS Quality Assurance Project

Central Level-2 (Integration) and Level-3 (End-to-End) quality assurance project for **EMUMS — Enterprise Multi-University Management System**.
This is a **testing & governance workspace only** — it contains zero business logic and does not duplicate any microservice.

## Structure

- `api-tests/` — Gateway, contract, and negative HTTP checks
- `integration-tests/` — Cross-service integration specs (Postgres, Redis, MinIO, Gateway)
- `e2e-tests/` — Browser/Playwright end-to-end journeys (scaffolded)
- `workflow-tests/` — Role-wise business workflow verification specs
- `security-tests/` — Auth, JWT, actuator, secret-hygiene, and RBAC checks
- `tenant-isolation-tests/` — Multi-tenant isolation specs (`UNIVERSITY_A` vs `UNIVERSITY_B`)
- `performance-tests/` — Latency, concurrency, and export-scale specs
- `regression-tests/` — Verified defect regression gates
- `test-data/` / `test-config/` / `test-utilities/` — Isolated test fixtures & helpers
- `monitoring/` — Continuous quality monitoring checklist & thresholds
- `reports/` — Complete evidence-based QA reports (`01`–`23` + `requirement-traceability.csv`)
- `evidence/` — Captured logs, outputs, and verification artifacts
- `scripts/` — Runnable baseline & security smoke scripts

## Quick Run

```bash
bash emums-quality-assurance/scripts/run-qa-baseline.sh
```
