# 12 — Security Testing Report

- **PASS:** Unauthenticated route blocking (11/11 HTTP 401), invalid JWT rejection (2/2 HTTP 401), `/actuator/env` lockout (5/5 HTTP 401), OWASP formula-injection sanitization in `SpreadsheetSanitizer` (unit-tested), magic-byte file signature checks & ClamAV scanner tests (unit-tested).
- **OPEN HIGH (`EMUMS-BUG-0001`):** Static scan detected hardcoded fallback passwords (`REDIS_PASSWORD` / `DB_PASSWORD`) in `application*.yml`/`yaml` across all 5 backend services. Remove defaults in production profiles and require environment/secret-manager injection.
- **NOTE:** `.permitAll()` hits (1 per service, 4 in `api-gateway`) correspond to public health/auth/CORS/Swagger paths — review before public internet exposure.
