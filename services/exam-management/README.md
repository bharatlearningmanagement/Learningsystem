# Examination Management Service

Spring Boot microservice for managing exam categories, draft exams, settings, sections, paper snapshots, schedules, candidate assignments and lifecycle publication. The service uses PostgreSQL/Flyway, the same HS256 JWT signing secret as Auth Service and API Gateway, and a transactional outbox for Kafka event delivery.

## Requirements and local setup

- Java 21 and Docker Compose
- PostgreSQL 17 (local installation or Compose)
- A shared `JWT_SECRET` with Auth Service and API Gateway; User Service and Question Bank integrations are needed for assignment and publishing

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

Requests from the frontend go through API Gateway on port `8080`, which validates the login session and forwards API calls to this service on port `5050`. Exam Management verifies the HS256 signature, expiry, configured `JWT_ISSUER` (default `auth-service`) and `JWT_AUDIENCE` (default `examination-service`) using the shared `JWT_SECRET`. Auth Service emits matching `JWT_ISSUER` and `JWT_AUDIENCE` claims; users must sign in again after changing these settings. Candidate access is granted to the `STUDENT` role as `CANDIDATE`. Management endpoints require the UUID `organisation_id` claim issued by Auth Service.

Auth Service issues the `organisation_id` claim using `DEFAULT_ORGANISATION_ID` (defaults to `30000000-0000-4000-8000-000000000002` for local development). Configure it to the organisation UUID used by this service and have users sign in again to receive a token with the claim. The Examination Assignment page is available only to `DEPARTMENT`, `CONSULTANT`, and `TEAMLEADER` roles; those roles can see published exams and assign active students in that organisation. Candidate eligibility is checked against Auth Service, configured with `USER_SERVICE_BASE_URL` (local default `http://localhost:8081`).

After updating Auth Service, rebuild and restart it so the `/auth/students` and candidate eligibility endpoints are available; users must sign in again to receive an organisation claim. Public `/auth/register` now only creates student accounts. Administrators provision EXAMINER and PROCTOR users through `POST /auth/admin/users`; only SUPER_ADMIN can provision ADMIN or SUPER_ADMIN accounts. The local demo student accounts are `student1@test.com`, `student2@test.com`, `student3@test.com`, and `student4@test.com`. To create published exam options for assignment, apply `src/main/resources/db/sample-candidate-exams.sql` after Flyway has migrated the `exam_management` schema, then assign them from the DEPARTMENT, CONSULTANT, or TEAMLEADER portal. The script deliberately creates no student assignments or question items; the seeded exams are for dashboard and assignment-flow testing, not exam delivery.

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

Only administrators can call `/publish`. Publication checks approval state, settings, section coverage, paper marks, at least one upcoming or in-progress schedule, and each question version's publication and answer-key availability. It then freezes and hashes the exact paper-item references, persists publication metadata and audit/history rows, updates the exam state and commits an `exam.published.v1` outbox event in the same transaction. After closing an exam, administrators release results using `POST /api/v1/exams/{examId}/results/publish`; release is blocked while attempts are active or grades are pending, and `AFTER_PUBLICATION` results remain hidden until this explicit release. Candidates use `GET /api/v1/candidate/exams` to view their own published assignments and active schedules and `/api/v1/candidate/exams/{examId}/paper` to receive sanitized question content during the active schedule. The candidate API never exposes answer keys. Candidate attempts, Question Bank-backed grading, metadata-only proctor event capture, paginated proctor event review at `/api/v1/exams/{examId}/proctor-events`, CSV assignment import and paginated assignment listing are implemented. Scheduled auto-submit can be enabled with `EXAM_AUTO_SUBMIT_ENABLED=true` and an explicitly configured `QUESTION_BANK_SERVICE_TOKEN` that the grading service accepts; failed attempts remain active and are retried by later scheduler polls, but a single grader request is not retried. Raw webcam/screen capture is intentionally not accepted; automatic selection criteria are recorded both per section and with the draft paper snapshot.

List exams with pagination and filters for status, category, examination type, mode, and partial name/code search, e.g. `GET /api/v1/exams?page=0&size=20&status=DRAFT&type=OBJECTIVE&mode=ONLINE&categoryId=<uuid>&q=java`. Sorting is allow-listed. Section responses derive question counts and marks from the latest draft paper, or the immutable published paper after publication. `GET /api/v1/exams/{examId}/audit-logs` returns paginated administrative audit history.

Categories support list, detail, create, update and soft-deactivation; existing exams retain references to deactivated categories, while new exams can only use active categories. `POST /api/v1/exams/{examId}/settings/validate` validates proposed settings without persisting them. The dashboard exposes examination filters, page navigation, section editing/reordering and calculated totals, settings validation, Question Bank selection, and audit history. `X-Correlation-ID` is echoed in responses and attached to structured problem responses.

## External service contracts

Set `USER_SERVICE_BASE_URL` for candidate validation and group membership. Candidate validation calls `GET /auth/candidates/{candidateId}/eligibility`; group assignment expands `GET /auth/groups/{groupId}/students`. Group membership is stored in the Auth Service database, scoped by the signed `organisation_id` claim, and limited to active student accounts. Section selection rules are available at `/api/v1/exams/{examId}/sections/{sectionId}/rule` (`GET` and draft-only `PUT`); automatic paper selection updates the rule. `filterCriteria` accepts only `difficulty`, `categoryId`, and `questionType`. Set `QUESTION_BANK_BASE_URL` for Question Bank operations. Publication calls `GET /api/v1/question-versions/{questionVersionId}/publication-validation` and expects `{"questionVersionId":"...","publishable":true,"answerKeyAvailable":true}`. Paper authoring searches published versions with `GET /api/v1/question-versions/search?published=true&size=50&difficulty=MEDIUM&categoryId=<uuid>&questionType=MCQ`; responses may be a JSON array or a page object with a `content` array, where each item contains `questionVersionId` (or `id`) and optional `difficulty` / `questionType`. The dashboard supports manual version choice and automatic filtered selection from up to 100 published results; selected filters are saved in the draft snapshot's JSONB selection criteria. Candidate paper access calls `GET ${QUESTION_BANK_CANDIDATE_VIEW_PATH}` for each published question version and forwards the candidate bearer token. The default path is `/api/v1/question-versions/{questionVersionId}/candidate-view`; set `QUESTION_BANK_CANDIDATE_VIEW_PATH` if the Question Bank uses another path. The endpoint must return `questionVersionId`, `questionType`, `content` (a text or structured JSON stem), and optional `options` (a JSON array of strings or structured choices). The examination service allowlists these fields, strips answer-key/correctness/solution fields recursively, and only serves papers for a candidate's own assigned exam during its active schedule. Configure the Question Bank's candidate-view endpoint to return published content and options but never answer keys. Missing configuration fails operations with `503`, and upstream errors fail closed.

Candidate attempt APIs are `POST /api/v1/candidate/exams/{examId}/attempts`, `PUT /api/v1/candidate/exams/attempts/{attemptId}/answers/{questionVersionId}`, `POST /api/v1/candidate/exams/attempts/{attemptId}/submit`, and `GET /api/v1/candidate/exams/attempts/{attemptId}`; the candidate's paginated history is `GET /api/v1/candidate/exams/attempts`. Attempts are owned by the authenticated candidate, limited by assignment and exam settings, deadline-capped by the schedule, and resume/restart/deny behavior follows the configured session recovery policy. String answers are accepted only for questions in the published snapshot. Submission calls the Question Bank grading contract at `POST ${QUESTION_BANK_GRADING_PATH}` (default `/api/v1/question-attempts/grade`) using the candidate bearer token; scheduled submissions use `QUESTION_BANK_SERVICE_TOKEN`. The request shape is `{"attemptId":"UUID","examId":"UUID","candidateId":"UUID","answers":[{"questionVersionId":"UUID","answer":"candidate response","marks":1.0,"negativeMarks":0.0}]}`; the response shape is `{"items":[{"questionVersionId":"UUID","awardedMarks":1.0}]}`. The grader must return exactly one score per submitted answer, with each score between the item's negative marks and maximum marks. Grade failures fail closed and do not submit the attempt. Candidate result scores are hidden unless the exam result-visibility setting permits them and, for `AFTER_PUBLICATION`, until an administrator explicitly releases them. Proctor metadata events are accepted at `POST /api/v1/candidate/exams/attempts/{attemptId}/proctor-events` only when the corresponding monitoring setting is enabled; only small scalar metadata fields are accepted, never webcam or screen media. Proctors review events via `GET /api/v1/exams/{examId}/proctor-events?page=0&size=50`.

Outbox delivery is at-least-once. Kafka consumers must deduplicate on `eventId`. Topics use the versioned event type as the topic name; exhausted retries are sent to `<event-type>.DLT`. Kafka broker bootstrap servers are configured with `KAFKA_BOOTSTRAP_SERVERS`.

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
