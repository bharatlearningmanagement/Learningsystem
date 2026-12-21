# Proctoring integration analysis

## Current application

The examination service is a Java 21, Spring Boot 4.2.1 application using
PostgreSQL and Flyway. Its configuration is in `src/main/resources/application.yml`.
Hibernate validates the schema; migrations V1-V15 must be treated as immutable.
Authentication uses Spring Security's JWT resource server; the subject and
`organisation_id` claims are UUIDs. `STUDENT` is mapped to `ROLE_CANDIDATE`.
The gateway also checks sessions. Identity and student accounts belong to Auth
Service, not to a local student table.

The React application routes students through `StudentShell` and privileged
users through `ExamManagementDashboard`. `CandidateExamPaperDialog` starts or
resumes attempts and optionally shows a local camera preview. That preview does
not transmit or record video and cannot establish monitoring readiness.

| Requirement | Existing component | Limitations |
| --- | --- | --- |
| Registration | `exam_assignments`, `ExamAssignmentRepository` | An assigned candidate is not the same as an approved academic enrolment. |
| Enrolment | `enrollment` module, V13-V15 | Applications can be submitted and reviewed, but document verification and approval are not implemented. No per-exam academic requirements are configured. |
| Eligibility | `CandidateEligibilityVerifier` | Checks account eligibility at assignment time through Auth Service; it is not an exam-entry eligibility service and its existing remote authorisation contract is not suitable for a student's token. |
| Start and recovery | `CandidateAttemptServiceImpl.start` | Locks the assignment and exam, checks publication, schedule, late entry and attempt count, then creates or recovers an attempt. It does not check enrolment, admit card, inspection, devices or live monitoring. |
| Paper | `CandidateExamServiceImpl.getAssignedPaper` | Requires an owned in-progress attempt within the active schedule and returns its pinned published paper. |
| Submission | `CandidateAttemptServiceImpl.submit` and expiry worker | Existing answers and deadline are stored on `exam_attempts`; no monitoring session is shut down. |
| Monitoring | `exam_proctor_events`, `ProctorAlertService`, `proctoring.incidentmanagement`, `proctoring.livemonitoring` | Candidate-reported events and technical issues with administrator review; browser heartbeats and reconnect gaps are available, but no video, evidence, disciplinary decisions or guaranteed detection of disconnects. |
| Staff access | `ExamAccessPolicy`, examiner delegations | Examiners have exam-scoped delegation; existing proctor event endpoints grant organisation-wide exam access to `PROCTOR`. There is no proctor-to-exam or proctor-to-candidate assignment. |
| Malware scanning | `DocumentMalwareScanner`, `ClamAvDocumentMalwareScanner` | Scanner is fail-closed but is not connected to uploads. A real daemon must be configured and reachable. |
| Media, OCR and real time | No exam-service adapter found | No implemented object-storage client, OCR provider, WebSocket signalling, WebRTC media service, or video processing was found in the inspected application paths. The selected MinIO and ClamAV deployments require integration and verification. |

## Integration boundaries

Use `com.lms.exam.proctoring` for new logical modules, not a separate
application. The exam domain continues to own assignments, attempts, schedules,
paper access and timing. Proctoring refers to their existing UUIDs and exposes
service interfaces to the exam-start and submission flows. Academic eligibility
and transient pre-exam readiness are distinct services composed by an entry
validation service.

For a **new** attempt, the combined decision must be evaluated inside the
start transaction with a documented, consistent locking order for assignment,
exam, applicable enrolment and verification state. It must fail closed if a
mandatory check cannot be verified. `RESTART` creates a new attempt and must
be checked; an already active `RESUME` must remain finishable after later
enrolment suspension or revocation. A failed monitoring activation must not
leave an incorrectly active attempt. External media operations cannot be made
atomic with PostgreSQL; use an explicit activation state and a recovery process
instead of assuming a distributed transaction. Paper access must follow the
final authorisation state, including existing active attempts during rollout.

Do not enable these checks until administrators can configure requirements and
complete verified enrolment, document and alternative-review workflows. The
previously selected fail-closed policy means published exams without
requirements cannot create new attempts; active attempts must remain usable.
Currently there is no path to approved enrolment, so enabling that policy alone
would prevent all new attempts. Existing start behaviour remains unchanged
until an end-to-end rollout is implemented.

## Schema and API changes needed

Add forward-only migrations after V17; do not change existing migration
checksums or use repair to conceal schema differences. Proposed tables, subject
to finalising each workflow and its constraints:

* Per-exam academic requirements, mandatory document requirements and
  proctoring policy; reuse `student_enrollments` and the institution/course
  catalogue.
* Admit-card documents, verification decisions and immutable review history;
  room inspections and their review history; device-check records and
  accessible alternative-verification decisions. Each must reference the
  existing assignment and enforce tenant and candidate ownership.
* Explicit proctor assignments and real-time media connection events; V17
  provides browser heartbeat sessions and gaps only. Extend or relate to
  `exam_proctor_events` rather than duplicate it.
* Evidence metadata and access audit, recordings and unique per-recording chunk
  sequences, incident evidence, expanded reviews and appeals. V16 provides
  technical incidents and append-only review history only. Store media outside
  PostgreSQL. Record incomplete and missing chunks explicitly.

Every new object reference needs appropriate foreign keys, tenant scoping,
status constraints, indexes and optimistic or pessimistic concurrency control.
Do not trust a candidate ID, evidence owner, reviewer ID or organisation ID
supplied by the browser. Preserve original evidence and store annotations and
review decisions separately. Retention and deletion must account for legal
holds and authorised access.

Follow the existing `/api/v1` convention and gateway routes. Add candidate
endpoints for admit cards, room inspection, checks, entry validation and
technical reports; add staff endpoints for assigned reviews, sessions,
evidence, recordings, incidents and appeals. Reuse
`POST /api/v1/candidate/exams/{examId}/attempts` for start, the existing
submission endpoint, and the existing candidate proctor-event endpoint where
its semantics are appropriate. Every new endpoint needs authentication,
ownership or explicit assignment checks, input limits and audited access for
sensitive data. Existing organisation-wide proctor-event access must not be
reused as authorisation for new media or evidence.

## Dependencies and risks

* MinIO needs a private bucket, service credentials, transport protection,
  server-side encryption, access and retention policies, and a tested recovery
  process. ClamAV must be available over an isolated network or protected
  tunnel; an unavailable scanner must reject uploads. Signature checks and
  extension checks are necessary but do not prove a document is safe or
  authentic.
* OCR output is preliminary; no automatic authenticity conclusion is supported.
  Until an actual provider and authoritative records are available, expose the
  capability as unavailable and route documents to authorised human review.
* Real-time video requires an authenticated signalling design and appropriately
  deployed media, STUN/TURN and network infrastructure. Browser-supplied device
  checks cannot prove continued device or monitoring availability. Missing
  streams, missing recording chunks and service outages must be visible and
  recoverable, not interpreted as misconduct.
* Policies must specify notice, lawful processing, accessibility alternatives,
  retention, review and appeal. AI observations are unverified alerts, never
  automatic disciplinary decisions; do not invent confidence scores.
* Add PostgreSQL migration and concurrency tests, role/tenant/assignment
  negative tests, upload and integrity tests, browser tests and recovery tests.
  Integration tests must exercise the real configured storage, scanning and
  media infrastructure before production claims are made.
