# Admission Management — Architectural Decision Records (ADR-001 to ADR-007)

## ADR-001: Admission Service Ownership
**Decision:** `admission-management` (port `8084`, `admission_db.admission_management`) is the independent authoritative owner of admission applications, applicant data, document metadata, workflow Steps 1–7, Department Verification, approval history, and admission audit events.

## ADR-002: Academic Master Data Reuse
**Decision:** `admission-management` stores only UUID references (`university_id`, `department_id`, `degree_id`, `programme_id`, `specialisation_id`, `academic_session_id`) and validates them via HTTP (`AcademicMasterClient`) against authoritative services (`exam-management` / `role-management`). Zero duplicate master tables and zero cross-DB foreign keys.

## ADR-003: Approval Workflow Separation
**Decision:** Admission approval uses dedicated tables (`admission_workflow_definition`, `admission_workflow_instance`, `admission_approval_history`) completely independent of `exam-management`'s `approval_workflows`. Neither workflow mutates the other.

## ADR-004: Department Verification Boundary (Step 7)
**Decision:** Per `IIMT_CDOE_Module_Structure.pdf`, workflow execution ends strictly at Step 7 (`DEPT_APPROVED_LOCKED_FOR_FEE` with generated `enrollment_number` and `locked_for_fee_payment = true`, or `DEPT_REJECTED`). No automatic fee deduction, wallet debit, student enrolment, account activation, LMS access, or examination eligibility is performed.

## ADR-005: Multi-Tenant & Hierarchy Security
**Decision:** Every admission query and mutation enforces both tenant isolation (`university_id` from trusted JWT/context) and PDF hierarchy isolation (`DEPARTMENT` = all in university, `CONSULTANT` = own `consultant_id`, `TEAMLEADER` = own `team_leader_id`, `VENDOR` = own `vendor_id`).

## ADR-006: Cross-Service Integration
**Decision:** External traffic routes through `api-gateway` (`:8080/api/v1/admissions/**`). Authentication uses shared JWT issued by `auth-service` (`:8081`). Academic validation calls `exam-management` (`:5050`) via `RestClient` with timeout and correlation ID propagation.

## ADR-007: CI/CD Acceptance Gates
**Decision:** Six mandatory acceptance gates (Master Data Ownership, Independent Workflows, Step 7 Boundary, Multi-Tenant Security, Cross-Service Integration, Production Readiness) must pass before deployment.
