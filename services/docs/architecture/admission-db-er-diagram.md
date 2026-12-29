# Admission Management — PostgreSQL ER Diagram & Indexing Strategy

Database: `admission_db` | Schema: `admission_management` | Migration: `V1__init_admission_schema.sql`

```mermaid
erDiagram
    admission_workflow_definition {
        uuid id PK
        varchar code
        int version_number
        varchar name
        int max_step "Always 7 (PDF boundary)"
        boolean active
        timestamptz created_at
    }

    admission_application {
        uuid id PK
        uuid university_id "External ref (no cross-DB FK)"
        uuid department_id "External ref (no cross-DB FK)"
        uuid degree_id "External ref (no cross-DB FK)"
        uuid programme_id "External ref (no cross-DB FK)"
        uuid specialisation_id "External ref (no cross-DB FK)"
        uuid academic_session_id "External ref (no cross-DB FK)"
        varchar application_ref UK "Unique per university_id"
        varchar enrollment_number UK "Assigned at Step 7 approval"
        uuid consultant_id
        uuid team_leader_id
        uuid vendor_id
        int current_step "CHECK BETWEEN 1 AND 7"
        varchar status "DRAFT..DEPT_APPROVED_LOCKED_FOR_FEE/DEPT_REJECTED"
        int workflow_version
        boolean locked_for_fee_payment
        bigint version "Optimistic lock"
    }

    admission_applicant {
        uuid id PK
        uuid application_id FK
        uuid university_id
        varchar full_name
        date date_of_birth
        varchar email
        varchar phone
        varchar highest_qualification
        numeric previous_percentage
    }

    admission_document {
        uuid id PK
        uuid application_id FK
        uuid university_id
        varchar document_type
        varchar file_name
        varchar content_type
        bigint size_bytes
        varchar object_key "MinIO ref (no binary blob)"
        boolean verified
    }

    admission_verification {
        uuid id PK
        uuid application_id FK
        uuid university_id
        int step_number "CHECK IN (5, 6, 7)"
        varchar verifier_role
        uuid verifier_id
        varchar decision
        text comments
        timestamptz decided_at
    }

    admission_approval_history {
        uuid id PK
        uuid application_id FK
        uuid university_id
        int from_step
        int to_step
        varchar from_status
        varchar to_status
        varchar action
        uuid actor_id
        varchar actor_role
        text comments
        timestamptz occurred_at
    }

    admission_audit_event {
        uuid id PK
        uuid application_id
        uuid university_id
        uuid actor_id
        varchar actor_role
        varchar event_type
        varchar previous_state
        varchar new_state
        varchar correlation_id
        text details
        timestamptz occurred_at
    }

    admission_application ||--|| admission_applicant : "has"
    admission_application ||--o{ admission_document : "contains"
    admission_application ||--o{ admission_verification : "reviewed_by"
    admission_application ||--o{ admission_approval_history : "tracks"
    admission_application ||--o{ admission_audit_event : "audits"
```

## Indexing Strategy
- `idx_adm_app_uni_status` on `(university_id, status)` — Dashboard KPIs & pending department queues.
- `idx_adm_app_vendor` on `(university_id, vendor_id)` — Vendor/Executive data isolation.
- `idx_adm_app_tl` on `(university_id, team_leader_id)` — Team Leader hierarchy isolation.
- `idx_adm_app_consultant` on `(university_id, consultant_id)` — Consultant hierarchy isolation.
- `idx_adm_app_dept` on `(university_id, department_id)` — Department verification scoping.
- `idx_adm_doc_app` on `(application_id)` — Document lookup per application.
- `idx_adm_ver_app` on `(application_id, decided_at DESC)` — Latest verification decisions.
- `idx_adm_hist_app` on `(application_id, occurred_at ASC)` — Chronological approval history.
- `idx_adm_audit_uni` on `(university_id, occurred_at DESC)` — Tenant-isolated audit trail.

## Ownership Guarantee
- **Zero duplicate academic master tables** (`universities`, `degrees`, `programmes`, `specialisations`, `academic_sessions`).
- **Zero cross-database foreign keys**.
- **Zero binary blobs** in PostgreSQL (object references point to MinIO).
