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

If startup reports a non-empty `public` schema without Flyway history, keep `DB_NAME=exam_db` and use the default `DB_SCHEMA=exam_management`. Flyway creates and migrates that isolated schema; it does not baseline or alter existing `public` objects. For a custom schema, set `DB_SCHEMA` consistently for the application.

## API documentation

Swagger UI: `http://localhost:5050/swagger-ui.html`  
OpenAPI JSON: `http://localhost:5050/v3/api-docs`

Requests from the frontend go through API Gateway on port `8080`, which validates the login session and forwards API calls to this service on port `5050`. Exam Management verifies the same signed, unexpired HS256 token using the shared `JWT_SECRET`. Candidate access is granted to the `STUDENT` role as `CANDIDATE`. Administrative endpoints also require a UUID `organisation_id` claim; the current Auth Service token does not issue this claim, so administrative user provisioning and organization-claim support must be configured before using those endpoints through this login flow.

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

`POST /api/v1/exams/{examId}/submit-review` and `/approve` perform only legal lifecycle transitions. Create sections at `/sections`, settings at `/settings`, schedules at `/schedules`, and draft paper snapshots/items at `/paper/snapshots`. Only admins can call `/publish`; publication checks the exam, sections, paper marks, schedules and the Question Bank answer-key validation service, then transactionally persists snapshot metadata, audit/history rows and an `exam.published.v1` outbox event. Candidates use `GET /api/v1/candidate/exams` to view their own published assignments and active schedules. That response intentionally contains no question or answer-key data; exam delivery/attempt APIs are not part of this service yet.

List exams with pagination and optional status filtering, e.g. `GET /api/v1/exams?page=0&size=20&status=DRAFT`. `X-Correlation-ID` is echoed in responses and attached to structured problem responses.

## External service contracts

Set `USER_SERVICE_BASE_URL` for candidate assignment validation. The adapter calls `GET /api/v1/candidates/{candidateId}/eligibility` and expects `{"candidateId":"...","eligible":true}`. Set `QUESTION_BANK_BASE_URL` for publication validation. The adapter calls `GET /api/v1/question-versions/{questionVersionId}/publication-validation` and expects `{"questionVersionId":"...","publishable":true,"answerKeyAvailable":true}`. These base URLs and response contracts should be aligned with the corresponding services before deployment; missing configuration fails those operations with `503`, not a permissive success.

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

Integration tests run Flyway against PostgreSQL and Kafka Testcontainers. They exercise the transactional outbox through a real Kafka broker and verify schema constraints, schedule exclusion, published paper immutability, and an authenticated end-to-end REST workflow. JWT tests cryptographically verify signed tokens against a local JWKS endpoint (issuer, audience, expiration, and signing-key checks). User Service and Question Bank client contracts run against local HTTP stubs, including unavailable and negative responses. These tests do not contact a deployed Keycloak, User Service, or Question Bank; configure their real endpoints and credentials separately for an environment smoke test. Docker must be running for `./mvnw test`.
