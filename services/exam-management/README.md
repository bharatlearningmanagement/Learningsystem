# Examination Management Service

Spring Boot microservice for managing exam categories, draft exams, settings, sections, paper snapshots, schedules, candidate assignments and lifecycle publication. The service uses PostgreSQL/Flyway, the same HS256 JWT signing secret as Auth Service and API Gateway, and a transactional outbox for Kafka event delivery.

## Requirements and local setup

- Java 21 and Docker Compose
- PostgreSQL 17 (local installation or Compose)
- A shared `JWT_SECRET` with Auth Service and API Gateway, or an explicitly configured Keycloak realm; User Service is needed for assignment

Set secrets in your shell or a local, untracked `.env` file. Do not commit credentials:

```sh
export DB_USER=postgres
export DB_PASSWORD='your-local-database-password'
export JWT_SECRET='the-same-secret-used-by-auth-service-and-api-gateway'
export USER_SERVICE_BASE_URL='https://user-service.example'
export QUESTION_BANK_BASE_URL='https://question-bank.example'
```

Start the complete local stack:

```sh
docker compose up --build
```

Or, when PostgreSQL and Kafka already run locally:

```sh
./mvnw spring-boot:run
```

The application creates/migrates its own PostgreSQL schema on startup. By default it connects to database `exam_db` and uses schema `exam_management`, leaving existing objects in `public` untouched. Configure `DB_URL`, `DB_USER` and `DB_PASSWORD` as needed; `DB_NAME` defaults to `exam_db` and `DB_SCHEMA` defaults to `exam_management`. `hibernate.ddl-auto=validate` prevents Hibernate from silently mutating the production schema. Do not run `src/main/resources/exam_db.sql`; the versioned migration in `src/main/resources/db/migration` is canonical. See [docs/database-schema.md](docs/database-schema.md) for all tables and constraints.

`exam_section_rules` is created by Flyway migration V1; the one-rule-per-section unique index is added by V3. Existing duplicate rules must be resolved before V3 can apply; find them with `SELECT section_id, COUNT(*) FROM exam_management.exam_section_rules GROUP BY section_id HAVING COUNT(*) > 1` (substitute your configured schema). Do not run the index statement by itself before migrations. If PostgreSQL reports `relation "exam_section_rules" does not exist`, connect to the configured database and check `SELECT to_regclass('exam_management.exam_section_rules');`, then start the service to apply Flyway migrations. Confirm `DB_SCHEMA` and the connected database are the same ones used by the application; the table may exist in a different schema or database.

If startup reports a non-empty `public` schema without Flyway history, keep `DB_NAME=exam_db` and use the default `DB_SCHEMA=exam_management`. Flyway creates and migrates that isolated schema; it does not baseline or alter existing `public` objects. For a custom schema, set `DB_SCHEMA` consistently for the application.

## API documentation

Swagger UI: `http://localhost:5050/swagger-ui.html`  
OpenAPI JSON: `http://localhost:5050/v3/api-docs`

Question paper search displays question text when supplied by the Question Bank;
the version UUID remains the identifier used to assign a question. Paper preview
loads question content without answer keys through the authorised exam/snapshot
content endpoint. If an external Question Bank omits text or its candidate-view
content is unavailable, the editor reports that the text is unavailable instead
of presenting the UUID as the question name.

See [proctoring integration analysis](docs/proctoring-integration-analysis.md) for the
current monitoring limitations and the proposed exam-entry and evidence boundaries.

### Technical issue reports

V16 allows candidates to report a technical issue from an active attempt using
`POST /api/v1/candidate/exams/attempts/{attemptId}/incidents` with
`{"description":"..."}`. The candidate and organisation come from the JWT.
The attempt must belong to that candidate and still be active. A report does not
pause the timer, automatically notify a supervisor, or indicate misconduct.

Administrators can use **Technical reports** on a published or historical exam.
The corresponding APIs are `GET /api/v1/exams/{examId}/incidents`,
`GET /api/v1/exams/{examId}/incidents/{incidentId}/history`, and
`POST /api/v1/exams/{examId}/incidents/{incidentId}/review`. Review requires
`{"version":0,"status":"UNDER_REVIEW","notes":"..."}` with the current version.
An open report can move to `UNDER_REVIEW`; a reviewed report can move to
`NEEDS_MORE_INFORMATION`, `DISMISSED`, or `RESOLVED`. A report needing more
information can return to review. Each change requires notes and is recorded in
append-only history. Proctors cannot access these reports until assignment-based
authorisation is implemented. Evidence, appeals and disciplinary decisions are
not supported. Reports contain free text and require operational access,
retention and deletion policies before production use.

### Connection heartbeats (not live video)

V17 adds browser heartbeat tracking for active examination attempts. The
candidate page sends a heartbeat approximately every 25 seconds while open, and
discloses this before starting. `POST
/api/v1/candidate/exams/attempts/{attemptId}/monitoring/heartbeat` uses the JWT
identity and organisation, checks attempt ownership and deadline, and creates
one session per attempt. It cannot prove a candidate is present or that a
camera, microphone, recording or video stream is working.

Administrators can use **Connection status** or
`GET /api/v1/exams/{examId}/monitoring/sessions`, and inspect recorded gaps with
`GET /api/v1/exams/{examId}/monitoring/sessions/{sessionId}/interruptions`.
Both accept `page` and `size`. Only attempts that have sent a heartbeat appear.
Statuses are calculated on read: `CONNECTED` means a recent heartbeat,
`INTERRUPTED` means the last heartbeat is stale, and `ENDED` means the attempt
has ended or reached its deadline. A gap is stored only when a later heartbeat
arrives; the recorded timestamps bound the gap and do not establish its cause.
The threshold is configured with `PROCTORING_HEARTBEAT_TIMEOUT` (default `90s`,
minimum `30s`, maximum `1h`); use a value that accommodates the heartbeat
interval and network delays. Proctors have no access until assignment-based
authorisation is implemented. No active notification, video, recording,
mandatory monitoring-readiness check, or misconduct conclusion is provided.
Deployments must establish appropriate notice, data retention and deletion
policies before production use.

### Enrolment foundation (incomplete)

V13 adds organisation-scoped institution and course catalogues. ADMIN and SUPER_ADMIN can
create entries using `POST /api/v1/enrollment-catalog/institutions` and
`POST /api/v1/enrollment-catalog/institutions/{institutionId}/courses`, with a JSON body
such as `{"name":"Example"}`. Students and administrators can list them using the
corresponding GET endpoints, with zero-based `page` and `size` (1–100) parameters.
Names are unique ignoring case within their organisation or institution respectively.
The gateway must be restarted with its updated route configuration.

V14 adds student applications through `POST /api/v1/enrollments`, `GET /api/v1/enrollments/me`,
`GET` and `PUT /api/v1/enrollments/{id}`, and `POST /api/v1/enrollments/{id}/submit`.
The create request contains `institutionId`, `courseId`, `academicYear` in `YYYY-YYYY` form,
and `semester`; updates contain `version` and an `application` object with those fields.
Submit requires `{"version":0}` with the current version. Students are identified from the
JWT, not from request parameters. Administrators can list pending applications, inspect their
history, and review or reject them through `/api/v1/admin/enrollments`. Administrative actions
also require the current version; rejection requires a reason in `remarks`.

The student **Enrolment** tab supports creating, editing and submitting applications and viewing
their status. Administrators can open **Enrolments** from the examination dashboard to create
institutions and courses, search pending applications, inspect their history, and review or reject
them. The interfaces expose only the implemented operations; document upload and approval are not
available.

A ClamAV streaming scanner component is present as a foundation for document uploads. Configure
`DOCUMENT_VERIFICATION_CLAMAV_HOST`, `DOCUMENT_VERIFICATION_CLAMAV_PORT`,
`DOCUMENT_VERIFICATION_CLAMAV_TIMEOUT_MILLIS` and `DOCUMENT_VERIFICATION_MAX_FILE_BYTES` when
deploying the future document pipeline. ClamAV's streaming protocol is unauthenticated and
unencrypted; use a trusted isolated network or an authenticated encrypted tunnel. The scanner
rejects unavailable or unrecognized responses; a clean scan is not proof of authenticity.
**No upload endpoint invokes the scanner yet**, and document storage and approval are not
implemented.

This workflow is incomplete. Document processing, enrolment approval, exam-specific requirements
and start-time eligibility enforcement are not implemented. Existing exams still use their
previous start behavior, including for students without an enrolment. Do not treat submission
as approval or deploy these changes as an eligibility control. V13 and V14 are additive and
do not backfill or modify existing exam data. Take a verified database
backup before migration; for recovery, restore the backup or deploy a reviewed corrective
migration. Do not edit an applied migration or use Flyway repair to hide schema differences.

Requests from the frontend go through API Gateway on port `8080`, which validates the login session and forwards API calls to this service on port `5050`. Exam Management verifies the HS256 signature, expiry, configured `JWT_ISSUER` (default `auth-service`) and `JWT_AUDIENCE` (default `examination-service`) using the shared `JWT_SECRET`. Auth Service emits matching `JWT_ISSUER` and `JWT_AUDIENCE` claims; users must sign in again after changing these settings. Candidate access is granted to the `STUDENT` role as `CANDIDATE`. Management endpoints require the UUID `organisation_id` claim issued by Auth Service.

For Keycloak instead of the shared-secret issuer, set `JWT_MODE=keycloak`, `KEYCLOAK_ISSUER` to the exact realm issuer URL, `KEYCLOAK_JWK_SET_URI` to that realm's HTTPS certificate endpoint, and `JWT_AUDIENCE` to the configured client audience. Configure Keycloak to issue a UUID subject, a UUID `organisation_id` claim, the audience and recognised realm roles. Only the selected mode is active; Keycloak mode does not accept existing shared-secret tokens. Protect and restrict the configured JWK endpoint, and use TLS in production.

Auth Service issues the `organisation_id` claim using `DEFAULT_ORGANISATION_ID` (defaults to `30000000-0000-4000-8000-000000000002` for local development). Configure it to the organisation UUID used by this service and have users sign in again to receive a token with the claim. The Examination Assignment page is available only to `DEPARTMENT`, `CONSULTANT`, and `TEAMLEADER` roles; those roles can see published exams and assign active students in that organisation. Candidate eligibility is checked against Auth Service, configured with `USER_SERVICE_BASE_URL` (local default `http://localhost:8081`).

After updating Auth Service, rebuild and restart it so the `/auth/students` and candidate eligibility endpoints are available; users must sign in again to receive an organisation claim. Public `/auth/register` now only creates student accounts. Administrators provision EXAMINER and PROCTOR users through `POST /auth/admin/users`; only SUPER_ADMIN can provision ADMIN or SUPER_ADMIN accounts. The local demo student accounts are `student1@test.com`, `student2@test.com`, `student3@test.com`, and `student4@test.com`. To create published exam options for assignment, apply `src/main/resources/db/sample-candidate-exams.sql` after Flyway has migrated the `exam_management` schema, then assign them from the DEPARTMENT, CONSULTANT, or TEAMLEADER portal. The script deliberately creates no student assignments or question items; the seeded exams are for dashboard and assignment-flow testing, not exam delivery.

New attempts must begin during an active schedule. When either the schedule disallows late entry or the exam policy is `DENY`, candidates may start within `EXAM_START_GRACE_MINUTES` (default 5) after the schedule begins. `ALLOW_WITH_GRACE` applies its configured limit, or the shorter limit if the schedule disallows late entry. Resuming an existing attempt is not treated as a new entry.

Candidates must start an attempt before requesting its paper. If enabled in the exam settings, question and option order are shuffled per attempt and remain stable on repeated requests while the Question Bank version content remains unchanged; a restarted attempt receives its own order.

When **Require camera during examination** is enabled in a draft exam's settings, the candidate exam page requires browser camera permission and a live camera preview before it starts or resumes an attempt. If the camera disconnects while the page is open, answering is disabled, the timer continues, and the page attempts to send a webcam-unavailable proctor event. Candidates may re-enable their camera or submit their existing answers. Camera access requires HTTPS or localhost. The preview is local: no video is recorded or sent to the server. This browser-side check can be bypassed by a modified client and cannot prove continuous camera use; it is not a secure proctoring or identity-verification system. Closing the page also stops the camera without guaranteeing an alert. Screen sharing and tab monitoring are not implemented by this camera check.

Use `PUT /api/v1/candidate/exams/attempts/{attemptId}/questions/{questionVersionId}/navigation` to track the current question and `PUT .../questions/{questionVersionId}/review` with `{"marked":true}` or `{"marked":false}` to change a review mark. If backward navigation is disabled, clients must navigate before saving an answer or changing its review mark; moving to an earlier question is rejected. Review marks are rejected when mark-for-review is disabled.

To process expired attempts without a candidate request, set `EXAM_AUTO_SUBMIT_ENABLED=true`. At the deadline the worker submits attempts whose exam has auto-submit enabled, and expires the others. Automatic submissions are saved as pending before grading; failed grading is retried by the worker without losing answers. When using an external Question Bank, configure its credentials and connectivity before enabling the worker.

The worker requires `QUESTION_BANK_SERVICE_TOKEN` only when `QUESTION_BANK_BASE_URL` selects an external Question Bank. Supply and rotate that token through your deployment's secret manager; restart the service after rotation because the token is read at startup. `EXAM_AUTO_SUBMIT_INTERVAL` defaults to `30s`. Monitor worker warnings and the `SUBMITTED`/`PENDING` backlog, for example:

```sql
SELECT COUNT(*) FROM exam_management.exam_attempts
WHERE status = 'SUBMITTED' AND grading_status = 'PENDING';
```

Finalization is batched and continues on subsequent polls. A grader outage leaves automatically submitted answers in the pending state for retry; it does not mean grading succeeded. The Question Bank must authorize the service token and handle retried grading requests safely.

Administrators can grant or revoke access using `PUT` or `DELETE /api/v1/exams/{examId}/examiners/{examinerId}` and list grants with `GET /api/v1/exams/{examId}/examiners`. Grants are scoped to the exam's organisation and audited. They are effective only while the matching authenticated user has the `EXAMINER` role and the same organisation claim; the grant itself does not verify the user against the identity provider.

If an approved exam needs paper changes before publication, an administrator can use **Return to draft** or `POST /api/v1/exams/{examId}/return-to-draft`. This withdraws approval and records the transition; the exam must be submitted and approved again before publication. Schedules for the same exam cannot overlap. An existing upcoming or in-progress schedule satisfies the scheduling requirement; a started schedule cannot be changed or cancelled.

Administrators can open **Submitted tests & results** on an examination to review submitted answers against the exact paper snapshot and inspect scores and outcomes. Only ADMIN and SUPER_ADMIN in the exam's organisation can use `GET /api/v1/exams/{examId}/submitted-attempts` and `GET /api/v1/exams/{examId}/submitted-attempts/{attemptId}`. Question content comes from the configured Question Bank and must remain available for historical versions; individual question grading breakdowns are not stored. Candidate identities are shown as UUIDs.

An attempt passes when its score meets the exam's passing marks and, when configured, its passing percentage of that attempt's maximum score; both thresholds are inclusive. Percentages use exact decimal comparison without rounding. An attempt with a zero maximum score cannot meet a configured percentage. Outcomes are per attempt, not an aggregated candidate result. Candidates see score and outcome according to **Result visibility**: after grading on submission, after result publication, or never for administrators-only exams. To publish results, an administrator closes the published examination and uses **Submitted tests & results → Publish results**. Publication is blocked while attempts remain active or submitted attempts are awaiting grading. Closing prevents new attempts, so ensure candidates have finished first. There is no manual grading, override, or unpublish operation.

Administrators can remove a draft exam with `DELETE /api/v1/exams/{examId}`. This is a soft delete: the exam and its configuration, paper, schedules, and audit and status history remain in the database, but the exam is no longer available through normal exam APIs. The exam code can be reused. Non-draft exams cannot be deleted; there is no restore API.

The Auth Service provides department membership as a prerequisite for future department-owned paper workflows. Administrators create departments with `POST /api/auth/departments` and `{"name":"Science"}`, list them with `GET /api/auth/departments`, and inspect or change members with `GET /api/auth/departments/{id}/members` and `PUT` or `DELETE /api/auth/departments/{id}/members/{userId}`. Department users can list their memberships at `GET /api/auth/departments/mine`. Only active `DEPARTMENT` accounts can be added. These APIs require an active session and the configured organisation; the existing Auth Service currently issues its single configured organisation to all users. Existing exam paper APIs do **not** yet enforce department ownership or consume these memberships.

### Published paper revisions

The exam owner, an assigned examiner, or an administrator can create a paper-only draft revision with `POST /api/v1/exams/{examId}/paper/revisions`. The response contains the new snapshot ID; its items are copied from the current published paper. Use the existing snapshot preview, item add/remove, and validation endpoints to edit it. Automatic selection is unavailable for revisions because it would change the published section rules. Only one revision draft is allowed at a time; discard it with `DELETE /api/v1/exams/{examId}/paper/revisions/{snapshotId}`.

An administrator publishes a validated revision with `POST /api/v1/exams/{examId}/paper/revisions/{snapshotId}/publish`. Publication rechecks settings, section coverage, marks and Question Bank publication/answer-key availability. It atomically publishes the immutable snapshot, changes the current-paper pointer, records an audit entry and enqueues `exam.paper.revised.v1`. The exam remains published; original approval and publication metadata are not overwritten. Existing attempts keep their pinned paper, including for answer validation and grading; new attempts use the new paper. Attempt creation and revision publication serialize on the examination row. Old snapshots and Question Bank versions must remain available for the lifetime of attempts and grading.

For example, after creating and editing a revision, an administrator publishes it with:

```sh
curl -X POST 'http://localhost:5050/api/v1/exams/<exam-uuid>/paper/revisions/<snapshot-uuid>/publish' \
  -H 'Authorization: Bearer <admin-token>' \
  -H 'X-Correlation-ID: 8b643fb3-8793-4f80-a8c7-8fdcddbd30dd'
```

The response is a `PaperSnapshotResponse` with the snapshot `id`, `examId`, `version`, `contentHash`, `status: "PUBLISHED"` and timestamps. The corresponding outbox payload follows the common event envelope:

```json
{
  "eventId": "<uuid>",
  "eventType": "EXAM_PAPER_REVISED",
  "version": 1,
  "aggregateId": "<exam-uuid>",
  "occurredAt": "2026-01-01T10:00:00Z",
  "correlationId": "<uuid>",
  "payload": {
    "examId": "<exam-uuid>",
    "previousSnapshotId": "<old-snapshot-uuid>",
    "paperSnapshotId": "<new-snapshot-uuid>"
  }
}
```

Flyway V7 backfills existing attempts from the exam's current paper. V9 then checks that each affected exam has exactly one published/retired paper, that the pinned snapshot is the current published paper, and that every stored answer belongs to it. If these conditions are not met, V9 stops startup without changing the existing mapping. Investigate the original paper history and preserve a verified attempt-to-snapshot mapping before planning a manual, reviewed remediation; do not use Flyway repair to bypass this check.

### Proctor alerts

Each accepted proctor event is also a durable alert; no second write or message delivery is needed. Proctors and administrators can poll `GET /api/v1/exams/{examId}/proctor-alerts?page=0&size=50` for unacknowledged alerts, or include `unacknowledgedOnly=false` to include acknowledged events. An owner or delegated examiner can also access alerts for their exam. All access is organisation-scoped; proctors currently have access to all exams in their organisation. Acknowledge an alert with `POST /api/v1/exams/{examId}/proctor-alerts/{eventId}/acknowledge`. Repeated acknowledgements are safe, preserve the first actor/time and create only one audit record. Existing recorded events are initially unacknowledged after migration.

Alerts are client-reported metadata, not trusted evidence that monitoring was continuously active. No webcam or screen media is captured, and the service does not independently detect unreported violations, block, or terminate attempts. Poll regularly and revisit the first page: offset pagination over a changing alert list does not guarantee a one-pass, gap-free stream. Client retries can create duplicate events and should be handled operationally. Retain events according to your organisation's privacy and retention requirements.

### Example: create and configure a draft exam

```sh
curl -X POST http://localhost:5050/api/v1/exams \
  -H "Authorization: Bearer $ACCESS_TOKEN" \
  -H 'Content-Type: application/json' \
  -H 'X-Correlation-ID: 8b643fb3-8793-4f80-a8c7-8fdcddbd30dd' \
  -d '{
    "code":"JAVA-2026-001",
    "name":"Java Developer Assessment",
    "categoryId":"<category-uuid>",
    "type":"OBJECTIVE",
    "mode":"ONLINE",
    "durationMinutes":90,
    "passingMarks":40,
    "passingPercentage":40,
    "instructions":"<p>Read each question carefully.</p>"
  }'
```

The response contains the exam UUID, `DRAFT` state, timestamps and optimistic-lock `version`. Use the version in the `If-Match` header for `PUT /api/v1/exams/{examId}`:

```sh
curl -X PUT http://localhost:5050/api/v1/exams/<exam-uuid> \
  -H "Authorization: Bearer $ACCESS_TOKEN" \
  -H 'If-Match: 0' \
  -H 'Content-Type: application/json' \
  -d '{ ... }'
```

`POST /api/v1/exams/{examId}/submit-review` and `/approve` perform only legal lifecycle transitions. `/return-to-draft` and `/archive` expose the remaining legal lifecycle transitions; every transition is checked against the state machine. Create sections at `/sections`, settings at `/settings`, schedules at `/schedules`, and draft paper snapshots/items at `/paper/snapshots`. Read an individual schedule at `/schedules/{scheduleId}`. Assign one candidate with `POST /assignments`, submit up to 500 candidate UUIDs to `/assignments/bulk`, upload a one-column CSV of candidate UUIDs to `/assignments/bulk/csv` (multipart field `file`, optional `maxAttempts`), or assign an Auth Service group with `/assignments/groups`; bulk results report assigned candidates and per-row/per-candidate validation rejections. The paginated listing is `/assignments/page?page=0&size=50`; the original unpaginated route remains available. Assignment attempts cannot exceed the examination's configured maximum. Cancel an active assignment with `/assignments/{assignmentId}/cancel`; cancellation preserves assignment history and an audit record. Group management is organisation-scoped in Auth Service: `POST /auth/groups` creates a group, `GET /auth/groups` lists groups, and `PUT /auth/groups/{groupId}/members` replaces its active-student membership. Group expansion and candidate eligibility are checked server-side using the caller's signed JWT; candidate IDs supplied by a browser are never trusted as eligible without Auth Service validation. Assignment and history writes are atomic and create transactional `exam.assignment.created.v1` outbox events.

Only administrators can call `/publish`. Publication checks approval state, settings, section coverage, paper marks, at least one upcoming or in-progress schedule, and each question version's publication and answer-key availability. It then freezes and hashes the exact paper-item references, persists publication metadata and audit/history rows, updates the exam state and commits an `exam.published.v1` outbox event in the same transaction. After closing an exam, administrators release results using `POST /api/v1/exams/{examId}/results/publish`; release is blocked while attempts are active or grades are pending, and `AFTER_PUBLICATION` results remain hidden until this explicit release. Candidates use `GET /api/v1/candidate/exams` to view their own published assignments and active schedules and `/api/v1/candidate/exams/{examId}/paper` to receive sanitized question content during the active schedule. The candidate API never exposes answer keys. Candidate attempts, Question Bank-backed grading, metadata-only proctor event capture, paginated proctor event review at `/api/v1/exams/{examId}/proctor-events`, CSV assignment import and paginated assignment listing are implemented. Raw webcam/screen capture is intentionally not accepted; automatic selection criteria are recorded both per section and with the draft paper snapshot.

List exams with pagination and filters for status, category, examination type, mode, and partial name/code search, e.g. `GET /api/v1/exams?page=0&size=20&status=DRAFT&type=OBJECTIVE&mode=ONLINE&categoryId=<uuid>&q=java`. Sorting is allow-listed. Section responses derive question counts and marks from the latest draft paper, or the immutable published paper after publication. `GET /api/v1/exams/{examId}/audit-logs` returns paginated administrative audit history.

Categories support list, detail, create, update and soft-deactivation; existing exams retain references to deactivated categories, while new exams can only use active categories. `POST /api/v1/exams/{examId}/settings/validate` validates proposed settings without persisting them. The dashboard exposes examination filters, page navigation, section editing/reordering and calculated totals, settings validation, Question Bank selection, and audit history. `X-Correlation-ID` is echoed in responses and attached to structured problem responses.

## External service contracts

Set `USER_SERVICE_BASE_URL` for candidate validation and group membership. Candidate validation calls `GET /auth/candidates/{candidateId}/eligibility`; group assignment expands `GET /auth/groups/{groupId}/students`. Group membership is stored in the Auth Service database, scoped by the signed `organisation_id` claim, and limited to active student accounts. Section selection rules are available at `/api/v1/exams/{examId}/sections/{sectionId}/rule` (`GET` and draft-only `PUT`); automatic paper selection updates the rule. `filterCriteria` accepts only `difficulty`, `categoryId`, and `questionType`.

The local Question Bank foundation provides `POST /api/v1/question-bank/questions`, `POST /api/v1/question-bank/questions/{questionId}/versions`, `GET /api/v1/question-bank/versions/{versionId}`, `POST /api/v1/question-bank/versions/{versionId}/publish`, and `GET /api/v1/question-bank/versions`. Administrators and department users can create and inspect questions; only administrators can publish them. Management responses contain correct-option information and must not be shared with candidates. Questions are organisation-scoped. The frontend accepts a subject name, and the service stores and reuses an organisation-scoped subject ID for each case-insensitive name. The listing accepts `subjectName` for exact case-insensitive filtering. Older versions that only have a subject ID remain unchanged and display as unnamed; a subject name can be supplied when creating a new version. Existing API clients may continue to supply `subjectId` instead of `subjectName`. This local subject list is not integrated with an external subject catalogue. The supported types are `SINGLE_CHOICE` and `MULTIPLE_CHOICE`. When `QUESTION_BANK_BASE_URL` is unset, exam-paper search uses published local versions from the exam's organisation; local search does not support exam category filters. When the URL is set, paper search uses the external service instead.

The version listing defaults to published versions; authenticated Question Bank managers can pass `status=DRAFT` to find drafts. Administrators can use `/admin/question-bank` and `/admin/departments` in the frontend, and department users can use `/department/question-bank` and `/department/departments`. Question Bank pages support draft creation, versioning, filtering and administrator publication; department pages support membership management for administrators and membership viewing for department users. These management screens do not implement paper approval or department-owned papers.

When `QUESTION_BANK_BASE_URL` is unset, publication validation, candidate delivery and grading use local published versions belonging to the exam's organisation. Candidate delivery returns only question text and option IDs/text. Single-choice answers are option UUID strings; multiple-choice answers are JSON arrays of option UUID strings. Multiple-choice grading requires an exact set match and awards no partial credit; incorrect answers receive the configured negative marks, while empty answers receive zero. Malformed or unknown option IDs are rejected. Candidate paper access still requires an authorised active attempt and schedule. The separate department-isolated paper approval and publication workflow is not yet implemented.

When `QUESTION_BANK_BASE_URL` is set, all Question Bank integrations use that external service. Publication calls `GET /api/v1/question-versions/{questionVersionId}/publication-validation` and expects `{"questionVersionId":"...","publishable":true,"answerKeyAvailable":true}`. External paper authoring searches `GET /api/v1/question-versions/search?published=true&size=50&difficulty=MEDIUM&categoryId=<uuid>&questionType=MCQ`; responses may be an array or a page object with a `content` array. Candidate paper access calls `GET ${QUESTION_BANK_CANDIDATE_VIEW_PATH}` for each published question version and forwards the candidate bearer token. The default path is `/api/v1/question-versions/{questionVersionId}/candidate-view`. The endpoint must return `questionVersionId`, `questionType`, `content`, and optional `options`; it must never return answer keys. The examination service strips answer-key/correctness/solution fields recursively. Upstream errors fail closed.

Candidate attempt APIs are `POST /api/v1/candidate/exams/{examId}/attempts`, `PUT /api/v1/candidate/exams/attempts/{attemptId}/answers/{questionVersionId}`, `POST /api/v1/candidate/exams/attempts/{attemptId}/submit`, and `GET /api/v1/candidate/exams/attempts/{attemptId}`; the candidate's paginated history is `GET /api/v1/candidate/exams/attempts`. Attempts are owned by the authenticated candidate, limited by assignment and exam settings, deadline-capped by the schedule, and resume/restart/deny behavior follows the configured session recovery policy. String answers are accepted only for questions in the pinned snapshot. Local grading uses the answer formats above. With an external Question Bank, submission calls `POST ${QUESTION_BANK_GRADING_PATH}` (default `/api/v1/question-attempts/grade`) using the candidate bearer token; scheduled submissions use `QUESTION_BANK_SERVICE_TOKEN`. The external request shape is `{"attemptId":"UUID","examId":"UUID","candidateId":"UUID","answers":[{"questionVersionId":"UUID","answer":"candidate response","marks":1.0,"negativeMarks":0.0}]}`; its response shape is `{"items":[{"questionVersionId":"UUID","awardedMarks":1.0}]}`. The grader must return exactly one score per submitted answer, with each score between the item's negative marks and maximum marks. Grade failures fail closed and do not submit the attempt. Candidate result scores are hidden unless the exam result-visibility setting permits them and, for `AFTER_PUBLICATION`, until an administrator explicitly releases them. Proctor metadata events are accepted at `POST /api/v1/candidate/exams/attempts/{attemptId}/proctor-events` only when the corresponding monitoring setting is enabled; only small scalar metadata fields are accepted, never webcam or screen media. Proctors review events via `GET /api/v1/exams/{examId}/proctor-events?page=0&size=50`.

### Kafka consumer idempotency

Outbox delivery is at-least-once: a crash after a Kafka send but before marking the outbox row published can produce duplicates. Producer idempotence does not remove this application-level duplication. This service has no downstream Kafka consumers; each consuming service must implement its own durable inbox in its own database. Topics use the versioned event type as the topic name, including `exam.paper.revised.v1`; exhausted retries are sent to `<event-type>.DLT`. Kafka broker bootstrap servers are configured with `KAFKA_BOOTSTRAP_SERVERS`.

For each logical consumer, process an event's `eventId` and business update in **one local database transaction**. Insert `(consumer_name, event_id)` into a table with a unique primary key using `ON CONFLICT DO NOTHING RETURNING ...`; only apply the business update when the insert returns a row. Roll back both on any failure. Acknowledge or commit the Kafka offset only after the database transaction commits; if a duplicate is seen, commit the offset after confirming the inbox row. For example, each consumer can provision:

```sql
CREATE TABLE processed_events (
    consumer_name VARCHAR(100) NOT NULL,
    event_id UUID NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (consumer_name, event_id)
);
```

Retain inbox records for at least the maximum topic retention, replay, DLT redrive and backup-restore horizon; deleting them earlier permits repeated effects. Redrives must preserve the original event ID. A new logical consumer or an intentional full rebuild needs its own consumer name and offset strategy. Side effects outside the consumer database require a separate transactional outbox or a downstream idempotency key; a local inbox alone cannot make external calls exactly once.

## Package structure

```text
com.lms.exam
├── api
│   ├── mapper      # MapStruct mappers
│   ├── request     # request DTOs
│   └── response    # response DTOs
├── application     # identity context and API error type
├── config          # security, integrations, JSON, scheduling
├── controller      # REST controllers and exception advice
├── domain          # domain enums
├── entity          # JPA entities
├── infrastructure  # Kafka outbox publisher
├── repository      # Spring Data persistence
└── service         # service interfaces and transactional implementations
    └── impl        # service implementations
```

## Tests

```sh
./mvnw test
```

Integration tests run Flyway against PostgreSQL and Kafka Testcontainers. They exercise the transactional outbox through a real Kafka broker and verify schema constraints, schedule exclusion, published paper immutability, and an authenticated end-to-end REST workflow. JWT tests cryptographically verify HS256 signatures, issuer, audience, and expiration. User Service and Question Bank client contracts run against local HTTP stubs, including unavailable and negative responses. These tests do not contact a deployed Keycloak, User Service, or Question Bank; configure their real endpoints and credentials separately for an environment smoke test. Docker must be running for `./mvnw test`.

| Area | Automated coverage |
|---|---|
| Database and migration | V1–V4 checksums, V4 data preservation, ambiguous snapshot rejection, exam constraints and immutable snapshots |
| Lifecycle and publication | Allowed transitions, publication validation, audit/outbox creation and invalid publication rollback |
| Revisions and attempts | Old/new snapshot isolation, candidate navigation/answers/grading, admin-only publication, discard and concurrent attempt start |
| Proctoring | Enabled/disabled event types, tenant and role boundaries, polling and idempotent acknowledgement |
| Auto-submit | Deadline finalization, pending grading, retry behavior and marking policy |
| Security and integrations | JWT validation and role mapping, delegation, mocked service contracts, and a real Kafka publish |

This is not the complete specification test matrix. In particular, production deployments still need end-to-end Keycloak and downstream-consumer idempotency tests, Kafka failure/DLT and replay tests, broader concurrency/load tests, and operational checks against the actual Question Bank and User Service.
