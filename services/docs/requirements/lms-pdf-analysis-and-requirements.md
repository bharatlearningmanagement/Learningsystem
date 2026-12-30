# EMUMS Learning Management Service — PDF Analysis, Section B Extraction & Gap Analysis

> **Mandatory Reference Documents Inspected Visually & Textually:**
> 1. **Doc 1:** `/Users/vivekksrivastava/Learningsystem/docs/IIMT_CDOE_Module_Structure.pdf` (1 page infographic)
> 2. **Doc 2:** `/Users/vivekksrivastava/Learningsystem/docs/Complete Student Lifecycle Workflow Diagram.pdf` (2 pages diagram)
>
> **Analysis Date:** 2026-12-30  
> **Target Service:** `learning-management` (port `8085`, DB `lms_db`, schema `learning_management`, gateway base `/api/v1/lms`)

---

## 1. Document 1 Summary (`IIMT_CDOE_Module_Structure.pdf`, Page 1)

- **Top-level Modules:**
  1. `1. ADMISSION PANEL` (End to End Admission Management) — owned by `admission-management`
  2. `2. LMS PANEL` (Learning Management System) — **owned by `learning-management`**
  3. `3. EXAMINATION PANEL` (Exam Management) — owned by `exam-management`
  4. `4. RESULT PANEL` (Result Processing & Reports) — owned by `exam-management`
- **Relevant LMS Workflow Steps (Admission Module — Stage 4: Admission Confirmation & Enrollment):**
  - **Step 10 — Admission Confirmed:** Enrollment Number generated; Admission letter / receipt; **Student record moved to LMS**; Notification to all levels (Vendor → TL → Consultant → Dept).
  - **Step 11 — Student LMS Access:** **Student added to LMS; Study material access activated; Course mapping done.**
  - **Step 12 — Track & Reports:** Department has full visibility across all modules (Admission, LMS, Exam, Result).
- **Data Visibility & Access Control:**
  - `DEPARTMENT (SUPER ADMIN)`: Full visibility across Admission, LMS, Exam, Result modules.
  - `CONSULTANT (ADMIN)`, `TEAM LEADER`, `VENDOR / EXECUTIVE`: Scoped strictly to Admission hierarchy; **no LMS content/assignment administration access**.

---

## 2. Document 2 Summary (`Complete Student Lifecycle Workflow Diagram.pdf`, Pages 1–2)

| Stage | Sub-Stage (Exact Title) | Page | Authoritative EMUMS Owner | Notes |
| --- | --- | --- | --- | --- |
| **A. ADMISSION & ENROLMENT** | 1. Student Registration Desk | p.1 | `admission-management` | Application & documents captured |
| A | 2. Scrutiny Desk | p.1 | `admission-management` | Completeness & deficiency notice |
| A | 3. Verification Desk | p.1 | `admission-management` | Eligibility & document verification |
| A | 4. Finance Desk | p.1 | `admission-management` (external/deferred) | Registration & 1st-sem fee reconciliation |
| A | 5. Enrolment Desk | p.1 | `exam-management` (`student_enrolments`) | Enrolment record & enrolment number generated |
| **B. LEARNING & ACADEMIC SUPPORT** | **Study Material (SLM)** | **p.1** | **`learning-management`** | **Approved SLM made available / dispatched to enrolled student** |
| **B** | **Learning Management System (LMS)** | **p.1** | **`learning-management`** | **Student login activated; e-content, learning resources, announcements, academic support accessed** |
| **B** | **Student Learning & Academic Engagement** | **p.1** | **`learning-management`** | **Self-study through SLM/LMS; prescribed activities, assignments / internal components** |
| **C. EXAMINATION & EVALUATION** | Examination Form & Eligibility | p.1 | `exam-management` | Exam schedule, form, fee, eligibility, admit card |
| C | CBT Mode Proctored Examination | p.2 | `exam-management` | Secure CBT + proctoring logs |
| C | Exam Response / Answer Data Capture | p.2 | `exam-management` | Time-stamped exam response submission |
| C | Evaluation & Answer Script Checking | p.2 | `exam-management` | Evaluator checking & marks approval |
| **D. RESULT PROCESSING & DECLARATION** | Award Sheet Preparation | p.2 | `exam-management` (consumes internal evidence from `learning-management`) | Internal / external components consolidated |
| D | Tabulation Register (TR) → Marksheet | p.2 | `exam-management` | TR, approval, declaration, marksheet |
| **E. COMPLETION, AWARD & DOCUMENT DELIVERY** | Degree Processing & Dispatch | p.2 | `exam-management` | Degree award list & dispatch |

---

## 3. Section B & LMS Requirement Extraction (`LMS-REQ-001` to `LMS-REQ-018`)

| ID | Classification | Source & Page | Module / Submodule | Exact Requirement & Business Objective | Roles & Responsibilities | Input / Output & Validations | Approvals / Security / Integration |
| --- | --- | --- | --- | --- | --- | --- | --- |
| `LMS-REQ-001` | `DOCUMENTED` | Doc 2 p.1, Sec B (SLM) | Study Material (SLM) / Digital Catalogue | Approved Self-Learning Material made available to enrolled students per subject & semester. | **Faculty/Admin:** create, upload, submit. **Dept/Uni Admin:** approve. **Student:** view/download mapped approved SLM. | **In:** `subjectId`, `programmeStructureId`, `semesterId`, title, version, PDF/file. **Out:** Approved SLM list + short-lived download URL. **Val:** Tenant match, active subject ref, approved status only for students. | Approval required before student visibility; MinIO/local tenant-isolated storage. |
| `LMS-REQ-002` | `DOCUMENTED` | Doc 2 p.1, Sec B (SLM) | Study Material (SLM) / Approval Workflow | Enforces "Approved" gate on SLM (and configurable on e-content/assignments). Creator cannot approve own submission. | **Creator:** Faculty/Dept. **Approver:** Department Admin / University Admin / Platform Admin. | States: `DRAFT → SUBMITTED → UNDER_REVIEW → APPROVED / REJECTED / RETURNED_FOR_CORRECTION`. Reject self-approval (`createdBy != approvedBy`). | Audit history in `lms_approval_history`; optimistic locking `@Version`. |
| `LMS-REQ-003` | `DOCUMENTED` | Doc 2 p.1, Sec B (SLM) | Study Material (SLM) / Dispatch Tracking | Approved SLM dispatched to enrolled students (digital availability or physical courier/post/handover tracking). | **Admin/Dept:** create dispatch record, update status, enter tracking ref. **Student:** view dispatch status & acknowledge receipt. | **In:** `slmId`, `studentId`, `enrolmentCode`, mode (`DIGITAL`, `COURIER`, `POST`, `HANDOVER`), trackingRef. **Val:** Only `APPROVED` SLM can be dispatched. | Enrolment verified against `exam-management`; audit trail kept. |
| `LMS-REQ-004` | `DOCUMENTED` | Doc 2 p.1, Sec B (LMS); Doc 1 p.1 Step 11 | LMS Access Gate / Activation | Student login activated (reusing EMUMS auth) and access gated strictly on authoritative academic enrolment + active status + course mapping. | **System:** enforce gate on every student LMS request. **Admin:** view/override hold reason if suspended/blocked. | **In:** JWT + `X-Tenant-Id`. **Checks:** `universityId` match, active enrolment (`ACTIVE`), `programmeStructureId`, `currentSemesterId`, mapped `subjectId`. | Calls `exam-management` `/api/v1/academic/enrolments/me` and `/programme-subject-mappings`. Zero competing enrolment master. |
| `LMS-REQ-005` | `DOCUMENTED` | Doc 2 p.1, Sec B (LMS) | Learning Content / E-Content & Resources | E-content and learning resources (PDF, DOC/DOCX, PPT/PPTX, video link, recorded lecture URL, study note) organised by subject, semester, and learning unit with versioning & publish/withdraw lifecycle. | **Faculty:** create/update/upload. **Admin/Dept:** publish/withdraw. **Student:** access published resources for enrolled subjects only. | **In:** `unitNumber`, `unitTitle`, `resourceType`, file or HTTPS URL, `subjectId`, `semesterId`. **Val:** HTTPS-only external URLs; magic-byte check on files. | Tenant isolation + subject-level student enrolment check. |
| `LMS-REQ-006` | `DOCUMENTED` | Doc 2 p.1, Sec B (LMS) | Academic Communication / Announcements | Announcements targeted at university, programme structure, semester, or subject; visible to enrolled students & staff. | **Faculty/Admin:** create, publish, archive/pin. **Student:** read active targeted announcements. | **In:** title, body, `scopeType` (`UNIVERSITY`, `PROGRAMME`, `SUBJECT`), target UUIDs, `publishAt`, `expiresAt`. | Scoped by `university_id` and enrolment target match. |
| `LMS-REQ-007` | `DOCUMENTED` | Doc 2 p.1, Sec B (LMS) | Academic Support / Query & Resolution | Students raise subject-linked academic support queries; faculty/support respond, track, resolve, reopen, close. | **Student:** create, view own, add follow-up, reopen. **Faculty/Dept/Admin:** assign, respond, resolve, close. | States: `OPEN → IN_PROGRESS → RESOLVED → CLOSED` (or `REOPENED`). **Val:** Student can only read/update own requests. | Optional attachment stored securely; full response timeline. |
| `LMS-REQ-008` | `DOCUMENTED` | Doc 2 p.1, Sec B (Engagement) | Learning Progress / Self-Study Tracking | Student undertakes self-study through SLM & LMS; track per-item completion and compute subject/semester progress percentages. | **Student:** mark SLM/e-content viewed/completed; view own progress. **Faculty/Admin:** monitor cohort progress. | Unique `(tenant, studentId, itemType, itemId)`. Rollup formula: completed / total active published items for subject+semester. | IDOR-safe: student can only mark/read own progress. |
| `LMS-REQ-009` | `DOCUMENTED` | Doc 2 p.1, Sec B (Engagement) | Learning Activities / Prescribed Activities | Prescribed learning activities (reading, discussion task, case study, self-assessment exercise) with instructions, deadlines, and student completion tracking. | **Faculty/Admin:** create, publish, archive. **Student:** view assigned, mark completed / submit reflection notes. | **In:** `subjectId`, `semesterId`, `activityType`, instructions, `dueAt`, `mandatory`. **Val:** Active subject mapping required. | Separate from formal CBT examinations. |
| `LMS-REQ-010` | `DOCUMENTED` | Doc 2 p.1, Sec B (Engagement); Doc 2 p.2 Sec D | Assignments / Internal Components | Assignments & internal assessment components: creation, publication, student submission (text + secure attachment), deadline/resubmission policy, faculty review, feedback, and internal score entry. | **Faculty/Admin:** create, publish, review, grade internal component. **Student:** view, submit, resubmit (if allowed), view feedback/score. | **In:** `maxMarks`, `weightagePct`, `dueAt`, `allowResubmission`, `maxAttempts`. **Val:** `score <= maxMarks`, deadline check unless late allowed, single active graded revision. | Distinct from `exam-management` formal exam scripts & results. |
| `LMS-REQ-011` | `DOCUMENTED` | Doc 1 p.1 (Module 2: LMS PANEL) | Frontend / LMS Panel | Integrated role-aware `LMS PANEL` inside existing EMUMS frontend (no separate login). | **Student:** Student LMS workspace. **Faculty/Dept:** Content, SLM, Assignments, Support. **Admins:** Oversight, Approvals, Reports, Dispatch. | Reuses EMUMS theme, branding, top bar, `api.ts`, `authStore`, `tenantStore`. | Backend `@PreAuthorize` matches UI visibility. |
| `LMS-REQ-012` | `DOCUMENTED` | Doc 1 p.1 Steps 10–11 | Integration / Post-Admission LMS Access | Upon admission confirmation & enrolment activation, student gains LMS access with mapped subjects & approved SLM activated (read-through enrolment gate + access status record). | **System/Admin:** activate/suspend/revoke LMS access state linked to authoritative `enrolmentCode` & `admissionRef`. | **In:** `studentId`, `enrolmentId`, `enrolmentCode`, `accessStatus` (`ACTIVE`, `SUSPENDED`, `HOLD`, `EXPIRED`, `COMPLETED`). | No duplicate student/enrolment master; `lms_student_access` tracks LMS-specific access state/overrides only. |
| `LMS-REQ-013` | `DOCUMENTED` | Doc 1 p.1 (Dept Super Admin / Step 12) | LMS Reporting & Analytics | Role-scoped LMS reports: SLM dispatch summary, resource publication & usage, assignment completion, internal score readiness, support SLA/status, student engagement. | **Dept/University/Platform Admin:** university-wide reports. **Faculty:** subject-scoped stats. **Student:** own progress only. | Tenant-scoped aggregates with pagination/filtering. | Blocks cross-university data leakage. |
| `LMS-REQ-014` | `DERIVED` | Doc 2 p.2 Sec D (Award Sheet) | Cross-Service Integration / Internal Component Evidence | Read-only tenant-scoped API providing approved LMS internal component scores (`studentId`, `enrolmentCode`, `subjectId`, `semesterId`, `internalScore`, `maxScore`) for `exam-management` Award Sheet consolidation. | **Consumer:** `exam-management` / `EXAM_CONTROLLER` / admins. | Only `APPROVED`/`GRADED` submissions exported; deterministic `submissionId` for idempotency. | LMS never writes to `exam_db`. |
| `LMS-REQ-015` | `DERIVED` | Supporting Doc 2 Sec B | Secure Storage / MinIO Integration | Tenant-isolated file storage for SLM PDFs, e-content attachments, assignment submissions, and support attachments with magic-byte checks, size/extension allowlists, and short-lived download URLs. | **System:** enforces `tenants/{universityId}/lms/...` keys. | Supports `MINIO_STORAGE_TYPE=minio` (live S3 presigned URLs) and `filesystem` fallback for dev. | Rejects path traversal & spoofed extensions; no public buckets. |
| `LMS-REQ-016` | `DERIVED` | Multi-Tenant EMUMS Architecture | Security & RBAC | JWT validation, `X-Tenant-Id` enforcement, new `LMS_*` permissions seeded in `role-management` (`V8`), correlation ID propagation, append-only audit logs, optimistic locking. | **Platform/Uni Admin:** manages permissions in `role-management`. **LMS:** validates actor & tenant on every call. | 14 `LMS_*` permission codes mapped to existing EMUMS roles. | Zero duplicate auth or role tables inside `lms_db`. |
| `LMS-REQ-017` | `UNRESOLVED` | Not in Doc 1 or Doc 2 Sec B | Live Video Classes / Attendance | Synchronous live-class scheduling/conferencing (Zoom/Meet/Teams) & automated attendance tracking are **NOT** mentioned in Section B. | Pending business decision. | N/A | **Excluded from MVP** to avoid inventing undocumented requirements. |
| `LMS-REQ-018` | `UNRESOLVED` | Doc 1 p.1 Step 10; Doc 2 p.1 Sec A | External Notification Channels | Generic "Notification to all levels" / communication mentioned; exact SMTP/SMS/WhatsApp vendor & templates unspecified for LMS events. | Pending business decision. | In-app notification event log (`lms_notifications`) persisted; external delivery deferred behind pluggable interface. | No hard-coded vendor credentials. |

---

## 4. Cross-Document Validation & Gap Analysis

| # | Area | Finding | Resolution / Handling |
| --- | --- | --- | --- |
| 1 | **Admission → LMS handoff** | Doc 1 Step 10 says "Student record moved to LMS" while Doc 2 Sec A finishes at Desk 5 (Enrolment Desk) before Sec B. | Treat **authoritative enrolment (`exam-management.student_enrolments` ACTIVE)** as the primary LMS access gate; do **not** grant full LMS access purely from `admission-management` application status. |
| 2 | **Finance hold vs. LMS access** | Doc 2 Sec A Desk 4 checks fee reconciliation before Desk 5 Enrolment; Doc 1 Step 8–9 uses Consultant Wallet. | `lms_student_access` supports `HOLD` / `SUSPENDED` status if enrolment is not `ACTIVE` or admin places a financial/academic hold. |
| 3 | **Internal components → Award Sheets** | Doc 2 Sec B lists "assignments / internal components" and Doc 2 Sec D lists "internal / external components and totals consolidated", with no explicit API contract between B and D. | Solved via `LMS-REQ-014`: read-only `GET /api/v1/lms/reports/internal-components` contract consumed by `exam-management`. |
| 4 | **Role naming mismatch** | Doc 1 mentions `DEPARTMENT`, `CONSULTANT`, `TEAM LEADER`, `VENDOR`; existing EMUMS also uses `FACULTY`, `DEPARTMENT_ADMIN`, `UNIVERSITY_ADMIN`, `PLATFORM_SUPER_ADMIN`, `EXAM_CONTROLLER`, `CANDIDATE`/`STUDENT`. | Normalized inside `LmsActor` (`CANDIDATE` and `STUDENT` both recognised as student; `CONSULTANT`/`TEAMLEADER`/`VENDOR` denied LMS authoring/admin access). |
| 5 | **SLM Approval Authority** | Doc 2 says "Approved Self-Learning Material" without naming the specific approving officer. | Configurable approval chain enforcing segregation of duties (`createdBy != approvedBy`) with `DEPARTMENT_ADMIN`, `DEPARTMENT`, `UNIVERSITY_ADMIN`, `PLATFORM_SUPER_ADMIN` authorised to approve. |
| 6 | **Resubmission / Late Penalty Policy** | Doc 2 mentions assignments/internal components without specifying late-submission penalties or max attempts. | Configurable per-assignment flags (`allowLateSubmission`, `allowResubmission`, `maxAttempts`) with safe defaults; exact institutional policy remains configurable. |
