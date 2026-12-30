# EMUMS Learning Management Service (`learning-management`) — Architecture & Ownership

## 1. Service Overview
- **Service Name:** `learning-management-service` (folder: `learning-management/`)
- **Default Port:** `8085`
- **API Gateway Route:** `/api/v1/lms` and `/api/v1/lms/**` → `http://localhost:8085`
- **Database:** `lms_db`, PostgreSQL schema `learning_management` (Flyway-managed, `ddl-auto: validate`)
- **Storage:** MinIO S3 (`MINIO_STORAGE_TYPE=minio`) with local filesystem fallback (`MINIO_STORAGE_TYPE=filesystem`)

## 2. Service Ownership Matrix (Zero Duplication)

| Domain / Data | Authoritative Owner | DB / Schema | Consumed by `learning-management` via |
| --- | --- | --- | --- |
| User auth, JWT issuance, passwords | `auth-service` (`:8081`) | `auth_db` | Bearer JWT validation (`HS256` shared secret) |
| Roles, permissions, dept/university memberships | `role-management` (`:8083`) | `role_db.role_management` | `V8__add_lms_permissions.sql` + `/api/v1/tenant/context` |
| Admission applications, docs, verification (Steps 1–7) | `admission-management` (`:8084`) | `admission_db.admission_management` | Read-only reference IDs (`admission_ref`) where present |
| Universities, degrees, programmes, sessions, semesters, subjects, programme-subject mappings | `exam-management` (`:5050`) | `exam_db.exam_management` | REST via `AcademicIntegrationClient` (UUID refs only) |
| Authoritative Student Enrolment & Eligibility | `exam-management` (`:5050`) | `exam_db.exam_management.student_enrolments` | `GET /api/v1/academic/enrolments/me` & `/eligibility` |
| Formal CBT Exams, Question Banks, Blueprints, Proctoring, Results, Marksheets | `exam-management` (`:5050`) | `exam_db.exam_management` | Read-only internal-component export API (`GET /api/v1/lms/reports/internal-components`) |
| **SLM, SLM Approval & Dispatch, E-Content, Announcements, Academic Support, Activities, Assignments / Internal Components, Learning Progress, LMS Audit & In-App Notifications** | **`learning-management` (`:8085`)** | **`lms_db.learning_management`** | **Authoritative owner** |

## 3. Student Enrolment Access Gate Flow

```mermaid
flowchart TD
    A["Authenticated Request (JWT + X-Tenant-Id)"] --> B["LmsActor validates sub, role, universityId"]
    B --> C{"Student / Candidate role?"}
    C -- No --> D["Role-based staff RBAC & university scope check"]
    C -- Yes --> E["Fetch authoritative enrolments from exam-management (/api/v1/academic/enrolments/me)"]
    E --> F{"Active enrolment in active university?"}
    F -- No --> G["403 LMS_ACCESS_DENIED (pending/suspended/missing enrolment)"]
    F -- Yes --> H["Check lms_student_access override (HOLD / SUSPENDED / EXPIRED)"]
    H -- Blocked --> G
    H -- Allowed --> I["Verify mapped subjectId & semesterId via /programme-subject-mappings"]
    I -- Mapped --> J["Grant Authorised LMS Access"]
    I -- Not Mapped --> K["403 SUBJECT_NOT_ASSIGNED"]
```

## 4. Assessment Separation Principle
- **`learning-management` owns:** Formative learning activities, assignments, submissions, faculty feedback, and internal component scores (with read-only export API for Award Sheets).
- **`exam-management` owns:** Formal CBT examinations, question banks, paper blueprints, exam scheduling, proctoring, formal evaluation scripts, TR, Award Sheets, marksheets, and degrees.

## 5. Role & Permission Matrix (`V8__add_lms_permissions.sql`)

| Permission Code | PLATFORM_SUPER_ADMIN / SUPER_ADMIN | MULTI_UNIVERSITY_ADMIN | UNIVERSITY_ADMIN / ADMIN | EXAM_CONTROLLER | DEPARTMENT_ADMIN / DEPARTMENT | FACULTY | EXAMINER / EVALUATOR | STUDENT / CANDIDATE | CONSULTANT / TEAMLEADER / VENDOR |
| --- | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: | :---: |
| `LMS_DASHBOARD_VIEW` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | — |
| `LMS_SLM_VIEW` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | — | ✓ (approved only) | — |
| `LMS_SLM_MANAGE` | ✓ | — | ✓ | — | ✓ | ✓ | — | — | — |
| `LMS_SLM_APPROVE` | ✓ | — | ✓ | — | ✓ | — | — | — | — |
| `LMS_SLM_DISPATCH` | ✓ | — | ✓ | — | ✓ | — | — | — | — |
| `LMS_CONTENT_VIEW` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ | — | ✓ (published only) | — |
| `LMS_CONTENT_MANAGE` | ✓ | — | ✓ | — | ✓ | ✓ | — | — | — |
| `LMS_ACTIVITY_MANAGE` | ✓ | — | ✓ | — | ✓ | ✓ | — | — | — |
| `LMS_ASSIGNMENT_MANAGE` | ✓ | — | ✓ | — | ✓ | ✓ | — | — | — |
| `LMS_ASSIGNMENT_SUBMIT` | — | — | — | — | — | — | — | ✓ | — |
| `LMS_ASSIGNMENT_REVIEW` | ✓ | — | ✓ | — | ✓ | ✓ | ✓ | — | — |
| `LMS_SUPPORT_CREATE` | — | — | — | — | — | — | — | ✓ | — |
| `LMS_SUPPORT_MANAGE` | ✓ | — | ✓ | — | ✓ | ✓ | — | — | — |
| `LMS_REPORT_VIEW` | ✓ | ✓ | ✓ | ✓ | ✓ | ✓ (subject) | ✓ (internal) | — | — |

## 6. Deployment & Environment Variables

| Variable | Default | Purpose |
| --- | --- | --- |
| `SERVER_PORT` | `8085` | HTTP port |
| `DB_URL` | `jdbc:postgresql://localhost:5432/lms_db` | PostgreSQL connection |
| `DB_SCHEMA` | `learning_management` | Isolated schema |
| `DB_USER` / `DB_PASSWORD` | `postgres` / *(secret)* | DB credentials |
| `JWT_SECRET` | *(required, ≥32 chars)* | Shared HS256 signing secret matching `auth-service` & `api-gateway` |
| `EXAM_MANAGEMENT_BASE_URL` | `http://localhost:5050` | Authoritative academic & enrolment API |
| `ROLE_MANAGEMENT_BASE_URL` | `http://localhost:8083` | Authoritative RBAC & tenant context API |
| `MINIO_STORAGE_TYPE` | `filesystem` | Set to `minio` for live S3 presigned URLs |
| `MINIO_ENDPOINT` / `MINIO_BUCKET` | `http://localhost:9000` / `emums-lms-content` | Object storage config |
| `LMS_STRICT_ENROLMENT_VALIDATION` | `true` | Fail closed when enrolment service denies or is unreachable |
| `LMS_MAX_FILE_BYTES` | `26214400` (25 MB) | Upload limit |
| `LMS_ALLOWED_EXTENSIONS` | `pdf,doc,docx,ppt,pptx,jpg,jpeg,png,mp4` | Allowed upload extensions |
