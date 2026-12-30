# EMUMS Autonomous Remediation & Verification Report (Latest)

- **Run Timestamp (UTC):** `2026-12-30T10:48:00Z`
- **Source Review:** [auto-review-latest.md](file:///Users/vivekksrivastava/Learningsystem/services/emums-quality-assurance/reports/auto-review-latest.md)
- **Scope:** Safe, minimal, non-destructive remediation pass (QA-01 & QA-02). No previously applied Flyway migrations modified, no secrets/auth policies changed, no tracked `target/` XMLs deleted.

---

## 1. Fixes Implemented & Verified

### QA-01 — Escape SQL `LIKE` Wildcards (`\`, `%`, `_`) [MEDIUM] — **CLOSED**
Reused existing `com.lms.exam.query.sql.JdbcUnifiedQueryBuilder.escapeLike(...)` (already in `emums-query-common:1.0.0`, which both `role-management` and `exam-management` depend on) and added `ESCAPE '\'` (or JPA `CriteriaBuilder.like(..., pattern, '\\')` in `ExaminationServiceImpl`).

**Application files modified:**
- [DepartmentService.java](file:///Users/vivekksrivastava/Learningsystem/services/role-management/src/main/java/com/lms/exam/role/service/DepartmentService.java) (`listDepartments`)
- [TenantManagementService.java](file:///Users/vivekksrivastava/Learningsystem/services/exam-management/src/main/java/com/lms/exam/tenantmanagement/service/TenantManagementService.java) (`listTenants`)
- [ExaminationServiceImpl.java](file:///Users/vivekksrivastava/Learningsystem/services/exam-management/src/main/java/com/lms/exam/service/impl/ExaminationServiceImpl.java) (`search`, JPA Criteria `escapeChar = '\\'`)
- [AcademicMasterServiceImpl.java](file:///Users/vivekksrivastava/Learningsystem/services/exam-management/src/main/java/com/lms/exam/service/academic/AcademicMasterServiceImpl.java) (`appendSearch`, shared by all 5 academic master list methods)
- [SubjectMasterServiceImpl.java](file:///Users/vivekksrivastava/Learningsystem/services/exam-management/src/main/java/com/lms/exam/service/academic/SubjectMasterServiceImpl.java) (`listSubjects`)
- [UniversityMasterServiceImpl.java](file:///Users/vivekksrivastava/Learningsystem/services/exam-management/src/main/java/com/lms/exam/service/academic/UniversityMasterServiceImpl.java) (`list`)

**Regression tests added:**
- [DepartmentServiceLikeEscapeTest.java](file:///Users/vivekksrivastava/Learningsystem/services/role-management/src/test/java/com/lms/exam/role/service/DepartmentServiceLikeEscapeTest.java) (1 test verifying `100%_CS\Dept` -> `%100\%\_cs\\dept%` with `ESCAPE '\'`)
- [LikeWildcardEscapingTest.java](file:///Users/vivekksrivastava/Learningsystem/services/exam-management/src/test/java/com/lms/exam/service/LikeWildcardEscapingTest.java) (5 tests covering `TenantManagementService`, `AcademicMasterServiceImpl`, `SubjectMasterServiceImpl`, `UniversityMasterServiceImpl`, and `ExaminationServiceImpl` for `A%B_C\D` -> `%a\%b\_c\\d%` with `ESCAPE '\'` / `'\\'`)

---

### QA-02 — Standardize Surefire Pattern for `api-gateway` (`*Tests.java`) [MEDIUM] — **CLOSED**
- **File modified:** [run-qa-baseline.sh](file:///Users/vivekksrivastava/Learningsystem/services/emums-quality-assurance/scripts/run-qa-baseline.sh)
- Documented and echoed the standardized Maven Surefire filter:
  `mvn -f <module>/pom.xml test -Dtest='!*IntegrationTest,*Test,*Tests' -Dsurefire.failIfNoSpecifiedTests=false`
- Verified `api-gateway` now executes both active test classes (`SecurityCorsTests`, `ExaminationRouteTests`) and exits `0`. (Note: `ApiGatewayApplicationTests.java` is entirely commented out in the repo.)

---

## 2. Exact Verification Test Results

| Module | Command | Exit | Tests Run | Failures | Errors | Skipped |
| --- | --- | --- | --- | --- | --- | --- |
| `role-management` | `mvn -f role-management/pom.xml test -Dtest='!*IntegrationTest,*Test,*Tests' -Dsurefire.failIfNoSpecifiedTests=false` | `0` | **25** (incl. 1 new) | **0** | **0** | **0** |
| `api-gateway` | `mvn -f api-gateway/pom.xml test -Dtest='!*IntegrationTest,*Test,*Tests' -Dsurefire.failIfNoSpecifiedTests=false` | `0` | **2** (`SecurityCorsTests`, `ExaminationRouteTests`) | **0** | **0** | **0** |
| `exam-management` | `mvn -f exam-management/pom.xml test -Dtest='!*IntegrationTest,!*ApplicationTests,!*FlywayUpgradeTests,*Test,*Tests' -Dsurefire.failIfNoSpecifiedTests=false` | `0` | **90** (incl. 5 new) | **0** | **0** | **0** |

*Note: `frontend` was not modified in this pass; no rebuild required.*

---

## 3. Skipped Items (Not Modified in This Safe Pass)

| ID | Severity | Reason Skipped |
| --- | --- | --- |
| **QA-03** | MEDIUM | Tracked stale Surefire XMLs under `exam-management/target/surefire-reports/` were **not** deleted blindly. Requires Docker-enabled Testcontainers run and human decision to untrack `target/` in git. |
| **QA-04** | LOW | Frontend bundle splitting / `ProfilePage` dynamic import warning deferred out of this backend safety pass. |
| **QA-05** | LOW | Dev Swagger/OpenAPI endpoints left accessible so local developer workflows are not broken without explicit approval. |

---

## 4. NEEDS_HUMAN_APPROVAL (Left Strictly Untouched)

| ID | Severity | Module | File Path & Line | Summary |
| --- | --- | --- | --- | --- |
| **H-01** | **HIGH** | `auth-service` | `auth-service/src/main/resources/application.yml:16` | Hardcoded Jasypt-encrypted DB password (`ENC(...)`) committed in YAML; migrate to `${DB_PASSWORD}` and rotate secret + master key. |
| **H-02** | **HIGH** | `api-gateway`, `auth-service`, `role-management`, `admission-management`, `exam-management` | `application.yaml` / `application.yml` | Committed plaintext default fallback passwords (`examProject@1987`, `minioadmin`, `postgres`). Remove defaults from base config and rotate shared credentials. |
| **H-03** | **MEDIUM** | `auth-service` | `auth-service/src/main/java/com/lms/exam/auth/security/SecurityConfig.java:29` | Broad `.requestMatchers("/auth/**").permitAll()` covers `/auth/admin/users/**` (currently mitigated by manual `authenticateStaff(...)` checks and gateway `401`). Narrowing `permitAll()` requires auth-policy coordination. |
