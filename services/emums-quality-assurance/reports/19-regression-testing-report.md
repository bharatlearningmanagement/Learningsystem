# 19 — Regression Testing Report

| Module | Command | Executed | Passed | Failed | Skipped | Status |
| --- | --- | ---: | ---: | ---: | ---: | --- |
| `emums-query-common` | `mvnw -o test` | 5 | 5 | 0 | 0 | **PASS** |
| `api-gateway` | `sh mvnw -o test` | 2 | 2 | 0 | 0 | **PASS** |
| `auth-service` | `sh mvnw -o test` | 10 | 10 | 0 | 0 | **PASS** |
| `role-management` | `mvnw -o test` | 24 | 24 | 0 | 0 | **PASS** |
| `admission-management` | `mvnw -o test` | 15 | 15 | 0 | 0 | **PASS** |
| `exam-management` (unit) | `mvnw -o -Dtest='!*IntegrationTest,*Test' test` | 71 | 71 | 0 | 0 | **PASS** |
| `frontend` | `npm run build` | — | — | 0 | 0 | **PASS** |
| **TOTAL UNIT TESTS** | | **127** | **127** | **0** | **0** | **PASS** |
