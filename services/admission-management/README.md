# Admission Management Microservice (`admission-management`)

Independent Spring Boot `4.2.1` (Java `21`) microservice implementing **Steps 1 through 7 (Department Verification)** of `IIMT_CDOE_Module_Structure.pdf`.

- **Port:** `8084`
- **Database:** `admission_db` (schema `admission_management`, Flyway `V1__init_admission_schema.sql`)
- **Gateway Route:** `/api/v1/admissions/**` → `http://localhost:8084`
- **Scope Boundary:** Terminates strictly at Step 7 (`DEPT_APPROVED_LOCKED_FOR_FEE` with Enrollment No. & `locked_for_fee_payment = true`, or `DEPT_REJECTED`). Steps 8–12 (fee payment, wallet deduction, student enrolment, LMS access) are out of scope.

## Endpoints
- `GET  /api/v1/admissions/dashboard` — Tenant-scoped admission counts
- `GET  /api/v1/admissions` — List applications scoped by PDF hierarchy (`VENDOR` / `TEAMLEADER` / `CONSULTANT` / `DEPARTMENT`)
- `GET  /api/v1/admissions/verifications/pending` — Pending queue for caller's role
- `POST /api/v1/admissions` — Step 1: Create draft application
- `GET  /api/v1/admissions/{id}` — Application details, documents & history
- `PATCH /api/v1/admissions/{id}` — Step 2: Fill/update student details
- `POST /api/v1/admissions/{id}/documents` — Step 3: Register document metadata (MinIO ref)
- `POST /api/v1/admissions/{id}/submit` — Step 4: Submit to Team Leader
- `POST /api/v1/admissions/{id}/team-leader-review` — Step 5: Request correction / Forward to Consultant
- `POST /api/v1/admissions/{id}/consultant-review` — Step 6: Request correction / Forward to Department
- `POST /api/v1/admissions/{id}/department-verification` — Step 7: Approve (assign Enrollment No. + lock) / Reject
- `GET  /api/v1/admissions/{id}/workflow` — Current workflow version, step & permitted next actions
- `GET  /api/v1/admissions/{id}/history` — Immutable approval history
- `GET  /api/v1/admissions/{id}/audit` — Tenant-isolated audit events

## Local Run
```bash
export JWT_SECRET="<same-secret-as-auth-service-min-32-chars>"
export DB_NAME=admission_db
./mvnw spring-boot:run
```
