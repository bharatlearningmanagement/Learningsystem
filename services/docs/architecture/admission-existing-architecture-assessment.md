# EMUMS Admission Management — Existing Architecture Assessment

## 1. Existing Service Inventory
| Service | Directory | Port | Database / Schema | Stack |
| --- | --- | --- | --- | --- |
| API Gateway | `api-gateway` | `8080` | Redis (rate limiting / session) | Spring Cloud Gateway WebFlux |
| Auth Service | `auth-service` | `8081` | `auth_db` (`public`) | Spring Boot 4, Java 21, AES-256-GCM field encryption |
| Role Management Service | `role-management` | `8083` | `role_db` (`role_management`) | Spring Boot 4.2.1, Java 21, Flyway, PostgreSQL |
| Examination Management Service | `exam-management` | `5050` | `exam_db` (`exam_management`) | Spring Boot 4.2.1, Java 21, Flyway, PostgreSQL, MinIO |
| Frontend Portal | `frontend` | `5173` | — | React, TypeScript, Vite, MUI v9 |
| Object Storage | `minio` | `9000` | MinIO buckets | S3-compatible storage |

## 2. Service Ownership Matrix
| Capability | Authoritative Owner | Admission Management Interaction |
| --- | --- | --- |
| Central Routing, Rate Limit, Correlation | `api-gateway` | Routes `/api/v1/admissions/**` to `http://localhost:8084` |
| Credentials, Passwords, JWT Issuance | `auth-service` | Validated via shared HMAC JWT / OAuth2 Resource Server |
| Roles, Permissions, University Membership | `role-management` | Consumes authoritative roles/scopes via JWT & HTTP client |
| Universities, Departments, Degrees, Programmes, Specialisations, Sessions | `exam-management` (`/api/v1/academic/**`) | Validated via HTTP client (`AcademicMasterClient`); stores UUID references only |
| Exams, Question Bank, Proctoring, Exam Approvals | `exam-management` | Zero shared mutable state |
| Admission Applications, Documents, Workflow Steps 1–7, Dept Verification | `admission-management` (`:8084`) | Authoritative owner (`admission_db.admission_management`) |

## 3. Existing Reusable Components
- JWT Resource Server security pattern (`SecurityConfiguration`) from `role-management`.
- `CorrelationIdFilter` header propagation (`X-Correlation-Id`).
- MinIO object-storage configuration convention (`MINIO_ENDPOINT`, `MINIO_BUCKET`, presigned/streamed access).
- Existing frontend shell (`ManagementShell`), `PortalNavigation`, `HeaderUserMenu`, and Plum & Teal MUI v9 theme.
- Existing roles already present in `auth-service` / `frontend`: `DEPARTMENT`, `DEPARTMENT_ADMIN`, `CONSULTANT`, `TEAMLEADER`, `VENDOR`, `UNIVERSITY_ADMIN`, `PLATFORM_SUPER_ADMIN`, `SUPER_ADMIN`.

## 4. Missing Functionality (Built in `admission-management`)
- Independent admission microservice (`admission-management`, port `8084`, `admission_db`).
- Versioned admission workflow engine covering **Steps 1–7** from `IIMT_CDOE_Module_Structure.pdf`.
- Hierarchy-scoped data isolation (`Consultant` → `Team Leader` → `Vendor/Executive`, full visibility for `Department`).
- Admission document metadata persistence + secure storage integration (no binary blobs in Postgres).
- Department Verification (Step 7) with enrollment number generation and `locked_for_fee_payment = true` boundary.
- Admission-specific approval history & immutable audit trail.

## 5. Compatibility Risks & Mitigations
- **Duplicate master tables:** Mitigated by storing UUID references only and validating via `AcademicMasterClient`.
- **Cross-service DB coupling:** Mitigated by dedicated `admission_db` with zero foreign keys to other databases.
- **Unauthorised cross-consultant / cross-TL access:** Mitigated by server-side hierarchy filters (`consultant_id`, `team_leader_id`, `vendor_id`) on every read/write query.
- **Unintended Step 8–12 side effects:** Mitigated by strictly terminating the workflow state machine at `DEPT_APPROVED_LOCKED_FOR_FEE` / `DEPT_REJECTED`.
