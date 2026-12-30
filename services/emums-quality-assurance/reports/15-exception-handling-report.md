# 15 — Exception Handling Report

- All 4 backend services map `QueryValidationException` cleanly (`400`/`403` structured errors with `fieldErrors` / `ProblemDetail`).
- Frontend `src/shared/api.ts` safely preserves binary `Blob`/`ArrayBuffer` responses and handles `401` session expiration cleanly.
- Fault-injection chaos tests (Postgres/Redis/MinIO outage simulation): `NOT_EXECUTED`.
