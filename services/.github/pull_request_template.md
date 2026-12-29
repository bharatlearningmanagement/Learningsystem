## Architectural Compliance Checklist (EMUMS Admission Management)

- [ ] No duplicate academic master data tables introduced (UUID references validated via API).
- [ ] Admission workflow remains independent from examination approval workflows.
- [ ] Workflow changes remain strictly within **PDF Steps 1–7** (ends at Department Verification).
- [ ] Step 7 does NOT trigger automatic fee payment, wallet deduction, student enrolment, or exam eligibility.
- [ ] Multi-tenant (`university_id`) and hierarchy (`vendor_id` / `team_leader_id` / `consultant_id`) isolation enforced server-side.
- [ ] No binary files stored in PostgreSQL (metadata + object storage reference only).
- [ ] Automated tests pass and Flyway migrations remain forward-compatible.
- [ ] All six mandatory acceptance gates are documented with evidence.
