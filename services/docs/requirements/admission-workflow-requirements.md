# EMUMS Admission Workflow Requirements (PDF Steps 1–7)

**Authoritative Reference:** `/Users/vivekksrivastava/Learningsystem/docs/IIMT_CDOE_Module_Structure.pdf` (*IIMT - CDOE | System Workflow & Module Structure*)

**Scope Boundary:** Implements **Step 1 through Step 7 (Department Verification)** inclusive. Steps 8–12 (Fee Payment, Wallet Deduction, Admission Confirmation, LMS Access, Tracking Reports) are **explicitly out of scope**.

## User Hierarchy & Data Visibility (PDF)
| Role | EMUMS Role Mapping | Capabilities | Isolation Rule |
| --- | --- | --- | --- |
| Department (Super Admin) | `DEPARTMENT`, `DEPARTMENT_ADMIN`, `UNIVERSITY_ADMIN`, `PLATFORM_SUPER_ADMIN`, `SUPER_ADMIN` | Full visibility, final verification (Step 7), approve/reject, assign Enrollment No., lock for fee payment | University/tenant scoped (platform admin across tenants) |
| Consultant (Admin) | `CONSULTANT` | Manage own team leaders & vendors, review forwarded apps (Step 6), check eligibility, forward to Department | Cannot access other consultants' data |
| Team Leader | `TEAMLEADER` | Manage own vendors, review submitted apps (Step 5), ask for correction, forward to Consultant | Cannot access other TLs' data |
| Vendor / Executive | `VENDOR` | Create applications (Step 1), fill details (Step 2), upload docs (Step 3), submit (Step 4), revise on correction | Access limited to own applications; no financial settings |

## Exact Workflow Steps (Steps 1–7)

| Step | PDF Step Name | Responsible Role | Status After Step | Key Actions & Rules | Next Permitted Transition |
| --- | --- | --- | --- | --- | --- |
| **1** | **New Application** | Vendor / Executive | `DRAFT` | Creates admission application record with tenant (`university_id`), hierarchy ownership (`consultant_id`, `team_leader_id`, `vendor_id`), unique `application_ref`. | Step 2 (Fill Details) |
| **2** | **Fill Student Details** | Vendor / Executive | `DRAFT` | Captures Personal, Academic, Course, Program, and Contact details. Validates academic IDs against authoritative master-data APIs. | Step 3 (Upload Documents) |
| **3** | **Upload Documents** | Vendor / Executive | `DRAFT` | Uploads required document metadata & object key (MinIO). Validates file type, size, tenant path isolation. No binaries stored in DB. | Step 4 (Submit Application) |
| **4** | **Submit Application** | Vendor / Executive | `SUBMITTED_TO_TL` | Validates mandatory student fields + required documents. Application goes to Team Leader for review. | Step 5 (TL Review) |
| **5** | **Team Leader Review** | Team Leader | `FORWARDED_TO_CONSULTANT` or `CORRECTION_REQUESTED` | Checks application & documents. May request correction (requires comment) or forward to Consultant. | Step 6 (`FORWARDED_TO_CONSULTANT`) or Step 2/3 (`CORRECTION_REQUESTED` → resubmit to TL) |
| **6** | **Consultant Review** | Consultant | `FORWARDED_TO_DEPARTMENT` or `CORRECTION_REQUESTED` | Verifies details & documents, checks eligibility, forwards to Department (or requests correction with comment). | Step 7 (`FORWARDED_TO_DEPARTMENT`) or Step 2/3 (`CORRECTION_REQUESTED`) |
| **7** | **Department Verification (IIMT - CDOE)** | Department (Super Admin) | `DEPT_APPROVED_LOCKED_FOR_FEE` or `DEPT_REJECTED` | Final verification. On **Approve**: assigns unique `enrollment_number` and sets `locked_for_fee_payment = true`. On **Reject**: records mandatory rejection reason. **STOP — no auto enrolment, no wallet deduction, no LMS/exam activation.** | **Terminal for this release** (Steps 8–12 out of scope) |
