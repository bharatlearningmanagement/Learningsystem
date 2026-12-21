# Examination database

The service owns the `exam_db` PostgreSQL database and manages its schema through the versioned SQL files in `src/main/resources/db/migration`. V1 defines the initial schema, V2 adds attempts and proctor events, V3 adds a section-rule uniqueness index, V4 adds result publication metadata, V5 adds attempt navigation and review state, V6 adds examiner delegations, V7 pins attempts to snapshots, V8 adds proctor alert acknowledgements, and V9 validates existing pins and adds paper revisions and snapshot immutability. Do not edit an applied migration or execute `exam_db.sql` as a Flyway migration: it is a pre-existing, standalone SQL artifact. Optional local seed statements are in `src/main/resources/db/sample-data.sql`.

## Tables and relationships

| Table | Purpose and key data |
|---|---|
| `exam_categories` | Service-owned category catalog; UUID PK, globally unique `category_code`, display name, active flag and timestamps. |
| `examinations` | Tenant-scoped exam metadata; UUID PK, unique `(organisation_id, exam_code)`, category FK, type/mode/duration, passing marks/percentage, sanitized instructions, lifecycle state, audit actors/timestamps, optimistic-lock `version`, and current published snapshot reference. |
| `exam_settings` | One-to-one exam configuration for randomization, navigation, marking, attempts, monitoring, results, late-entry policy and recovery policy. |
| `exam_sections` | Ordered exam sections; unique `(exam_id, sequence_no)`. A composite `(id, exam_id)` key supports section-to-exam consistency in paper items. |
| `exam_section_rules` | Manual/automatic selection rules per section; JSONB contains the flexible Question Bank filter criteria (difficulty, category, question type). |
| `exam_paper_snapshots` | Versioned paper header, content hash, selection criteria and draft/published/retired state; unique `(exam_id, version_no)`. |
| `exam_paper_revisions` | Controlled revision snapshot and its source; composite foreign keys require both snapshots to belong to the same exam. |
| `exam_paper_items` | Exact question-version references, section, order and marks in a snapshot. Composite foreign keys ensure the section and snapshot belong to the same exam. |
| `exam_schedules` | Exam schedule window, IANA time-zone label, late-entry flag and status. |
| `exam_assignments` | Candidate assignment state, attempt limit and assigning actor. Candidate UUID is an external User Service reference. |
| `exam_attempts` | Candidate attempts, answers, timing, grading state and score, with an immutable same-exam paper snapshot reference. |
| `exam_proctor_events` | Client-reported events, constrained metadata and optional first acknowledgement actor/time; each event is also a polling alert. |
| `exam_examiner_delegations` | Administrator-granted per-exam access for an external examiner UUID; unique per exam and examiner. |
| `exam_assignment_history` | Append-only status history for each assignment. |
| `exam_status_history` | Append-only examination lifecycle transition history. |
| `exam_audit_logs` | Administrative before/after audit documents and correlation ID. JSONB is used only for these change documents. |
| `outbox_events` | Durable event envelope, payload, retry state and publication timestamps for asynchronous Kafka delivery. |
| `enrollment_institutions` | Organisation-scoped institution catalogue; case-insensitive unique names per organisation. |
| `enrollment_courses` | Institution-specific course catalogue; a composite foreign key prevents cross-organisation links. |
| `student_enrollments` | Organisation-scoped student applications with course/academic period, lifecycle status and optimistic version. Student UUIDs refer to Auth Service. |
| `enrollment_audit_logs` | Append-only enrolment action and status history, tied to the same organisation and student as the application. |
| `monitoring_incidents` | Candidate-reported technical issues linked to an existing attempt, with review status and optimistic version. |
| `monitoring_incident_history` | Append-only creation and administrator review history for technical incidents. |
| `monitoring_sessions` | One heartbeat session per existing attempt; records the last heartbeat received by the server. |
| `monitoring_connection_interruptions` | Append-only bounded heartbeat gaps recorded on reconnection. |

V13 introduces the institution and course catalogue; V14 adds an incomplete enrolment workflow.
V15 makes enrolment audit logs append-only.
V16 adds technical issue reporting and review; it does not create live monitoring,
evidence storage, eligibility checks or disciplinary workflows.
V17 adds heartbeat sessions and reconnection-gap history; connection status is
derived from the attempt state and heartbeat age, not video stream status.
Document verification, enrolment approval, exam-specific requirements and eligibility enforcement
are not implemented yet; submitted enrolments do not establish a student's eligibility.

`exam_section_paper_totals` is a view, not a stored table: it calculates marks and question counts from items in the exam's current published snapshot. Draft paper totals should be calculated against the draft snapshot being validated.

UUIDs for organisations, users/candidates and Question Bank question versions are external references. The schema deliberately creates no foreign keys into other microservices' databases.

## Database invariants

- UUIDs default to `gen_random_uuid()`; all stored instants use `TIMESTAMPTZ`. Hibernate JDBC time zone is configured as UTC.
- Checks enforce valid exam, schedule, assignment and paper statuses, positive durations/attempt counts/sequences/marks, non-negative passing/negative marks, and passing percentage from 0 to 100.
- `uq_examinations_organisation_code` enforces code uniqueness per organisation. The partial assignment index permits historical cancelled/completed rows but only one active assignment for an exam/candidate pair.
- The `btree_gist` exclusion constraint rejects overlapping `[start, end)` active schedules for a single exam while allowing adjacent windows. Provision this trusted PostgreSQL extension before migrations if the deployment role cannot create it.
- Published exam metadata/settings/sections/rules and published paper contents are protected by database triggers. Paper items can only be modified while their parent snapshot is a draft. A published paper revision is a new snapshot, not an update to the old one.
- An attempt's snapshot reference cannot be changed after insertion. V7 backfills it from the exam's current paper; V9 checks existing snapshot history and answers and stops if that mapping is ambiguous. Investigate and reconcile against verified historical records before upgrading.
- Schedule conflict detection, uniqueness and published-paper immutability are database-enforced. Passing marks versus total paper marks, lifecycle transition policy, authorization, rich-text sanitization and external candidate/question validation remain application responsibilities.

## Indexes and query paths

The migration indexes tenant/status/creation-time exam search, category and creator filters, section order and rule lookup, paper versions/items/question references, exam schedule retrieval/time scans, candidate assignments/history, exam transition/audit history, and pending outbox delivery. It also creates the unique partial active-assignment index and the GiST schedule exclusion index.

## Applying migrations

Provision the database and migration role in PostgreSQL first. The default database name is `exam_db` and the default schema is `exam_management`; set `DB_NAME` or `DB_SCHEMA` to use different names, or set `DB_URL` to provide the JDBC URL. Configure `DB_USER` and `DB_PASSWORD`, then start the service; Flyway creates the service schema and applies pending migrations at startup. Hibernate is set to `ddl-auto: validate`; it does not create or alter schema.

The isolated schema allows the service to use an existing database such as `exam_db` without colliding with tables in `public`. If Flyway reports a non-empty schema without a history table, verify that `DB_SCHEMA` is set to a new, service-owned schema. Do not enable `baseline-on-migrate` for an unverified schema: baselining could skip the canonical initial migration and leave required tables or columns missing. Do not manually execute `src/main/resources/exam_db.sql`.

For local sample data, run `src/main/resources/db/sample-data.sql` after Flyway has created the schema. It inserts one category and an example draft exam; it is deliberately not executed automatically in production. The local-only `src/main/resources/db/sample-candidate-exams.sql` script creates four published, empty-paper exams with upcoming, in-progress, past-schedule, and schedule-pending examples, but does not assign candidates. Assign them through the management portal. These records are for dashboard and assignment-flow testing, not exam delivery. This script is not run by Flyway.
