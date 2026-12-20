CREATE DATABASE exam_db;
CREATE TABLE exam_categories (
                                 id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                 category_code VARCHAR(50) NOT NULL UNIQUE,

                                 category_name VARCHAR(150) NOT NULL,

                                 description TEXT,

                                 is_active BOOLEAN NOT NULL DEFAULT TRUE,

                                 created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

                                 updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE TABLE examinations (

                              id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                              organisation_id UUID NOT NULL,

                              exam_code VARCHAR(50) NOT NULL,

                              exam_name VARCHAR(255) NOT NULL,

                              description TEXT,

                              category_id UUID NOT NULL
                                  REFERENCES exam_categories(id),

                              exam_type VARCHAR(30) NOT NULL,

                              exam_mode VARCHAR(30) NOT NULL,

                              duration_minutes INTEGER NOT NULL,

                              passing_marks NUMERIC(10,2) NOT NULL DEFAULT 0,

                              instructions TEXT,

                              status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',

                              created_by UUID NOT NULL,

                              approved_by UUID,

                              published_by UUID,

                              published_at TIMESTAMPTZ,

                              created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

                              updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

                              version BIGINT NOT NULL DEFAULT 0,

                              CONSTRAINT uq_exam_code
                                  UNIQUE (organisation_id, exam_code),

                              CONSTRAINT chk_exam_duration
                                  CHECK (duration_minutes > 0),

                              CONSTRAINT chk_exam_passing_marks
                                  CHECK (passing_marks >= 0),

                              CONSTRAINT chk_exam_type
                                  CHECK (
                                      exam_type IN (
                                                    'OBJECTIVE',
                                                    'DESCRIPTIVE',
                                                    'MIXED',
                                                    'CODING'
                                          )
                                      ),

                              CONSTRAINT chk_exam_mode
                                  CHECK (
                                      exam_mode IN (
                                                    'ONLINE',
                                                    'OFFLINE',
                                                    'HYBRID'
                                          )
                                      ),

                              CONSTRAINT chk_exam_status
                                  CHECK (
                                      status IN (
                                                 'DRAFT',
                                                 'READY_FOR_REVIEW',
                                                 'APPROVED',
                                                 'PUBLISHED',
                                                 'CLOSED',
                                                 'CANCELLED',
                                                 'ARCHIVED'
                                          )
                                      )
);
CREATE TABLE exam_settings (

                               id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                               exam_id UUID NOT NULL UNIQUE
                                   REFERENCES examinations(id),

                               shuffle_questions BOOLEAN NOT NULL DEFAULT FALSE,

                               shuffle_options BOOLEAN NOT NULL DEFAULT FALSE,

                               negative_marking BOOLEAN NOT NULL DEFAULT FALSE,

                               allow_back_navigation BOOLEAN NOT NULL DEFAULT TRUE,

                               allow_mark_for_review BOOLEAN NOT NULL DEFAULT TRUE,

                               auto_submit BOOLEAN NOT NULL DEFAULT TRUE,

                               max_attempts INTEGER NOT NULL DEFAULT 1,

                               webcam_required BOOLEAN NOT NULL DEFAULT FALSE,

                               screen_sharing_required BOOLEAN NOT NULL DEFAULT FALSE,

                               tab_change_monitoring BOOLEAN NOT NULL DEFAULT FALSE,

                               result_visibility VARCHAR(30)
                                   NOT NULL DEFAULT 'AFTER_PUBLICATION',

                               created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

                               updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

                               CONSTRAINT chk_max_attempts
                                   CHECK (max_attempts > 0),

                               CONSTRAINT chk_result_visibility
                                   CHECK (
                                       result_visibility IN (
                                                             'AFTER_SUBMISSION',
                                                             'AFTER_PUBLICATION',
                                                             'ADMIN_ONLY'
                                           )
                                       )
);
CREATE TABLE exam_sections (

                               id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                               exam_id UUID NOT NULL
                                   REFERENCES examinations(id),

                               section_name VARCHAR(255) NOT NULL,

                               description TEXT,

                               sequence_no INTEGER NOT NULL,

                               duration_minutes INTEGER,

                               total_marks NUMERIC(10,2) NOT NULL DEFAULT 0,

                               created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

                               updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

                               CONSTRAINT uq_exam_section_sequence
                                   UNIQUE (exam_id, sequence_no),

                               CONSTRAINT chk_section_sequence
                                   CHECK (sequence_no > 0),

                               CONSTRAINT chk_section_duration
                                   CHECK (
                                       duration_minutes IS NULL
                                           OR duration_minutes > 0
                                       ),

                               CONSTRAINT chk_section_marks
                                   CHECK (total_marks >= 0)
);
CREATE TABLE exam_paper_snapshots (

                                      id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                      exam_id UUID NOT NULL
                                          REFERENCES examinations(id),

                                      version_no INTEGER NOT NULL,

                                      content_hash VARCHAR(128) NOT NULL,

                                      status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',

                                      created_by UUID NOT NULL,

                                      created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

                                      published_at TIMESTAMPTZ,

                                      CONSTRAINT uq_exam_paper_version
                                          UNIQUE (exam_id, version_no),

                                      CONSTRAINT chk_paper_version
                                          CHECK (version_no > 0),

                                      CONSTRAINT chk_paper_status
                                          CHECK (
                                              status IN (
                                                         'DRAFT',
                                                         'PUBLISHED',
                                                         'RETIRED'
                                                  )
                                              )
);
CREATE TABLE exam_paper_items (

                                  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                  snapshot_id UUID NOT NULL
                                      REFERENCES exam_paper_snapshots(id),

                                  section_id UUID NOT NULL
                                      REFERENCES exam_sections(id),

                                  question_version_id UUID NOT NULL,

                                  sequence_no INTEGER NOT NULL,

                                  marks NUMERIC(10,2) NOT NULL,

                                  negative_marks NUMERIC(10,2)
                                      NOT NULL DEFAULT 0,

                                  CONSTRAINT uq_paper_question_sequence
                                      UNIQUE (snapshot_id, section_id, sequence_no),

                                  CONSTRAINT chk_question_sequence
                                      CHECK (sequence_no > 0),

                                  CONSTRAINT chk_question_marks
                                      CHECK (marks > 0),

                                  CONSTRAINT chk_negative_marks
                                      CHECK (negative_marks >= 0)
);
CREATE TABLE exam_schedules (

                                id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                exam_id UUID NOT NULL
                                    REFERENCES examinations(id),

                                start_time TIMESTAMPTZ NOT NULL,

                                end_time TIMESTAMPTZ NOT NULL,

                                time_zone VARCHAR(80) NOT NULL DEFAULT 'UTC',

                                late_entry_allowed BOOLEAN NOT NULL DEFAULT FALSE,

                                status VARCHAR(30) NOT NULL DEFAULT 'SCHEDULED',

                                created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

                                updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

                                CONSTRAINT chk_exam_schedule_time
                                    CHECK (end_time > start_time),

                                CONSTRAINT chk_schedule_status
                                    CHECK (
                                        status IN (
                                                   'SCHEDULED',
                                                   'CANCELLED',
                                                   'COMPLETED'
                                            )
                                        )
);
CREATE TABLE exam_assignments (

                                  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                  exam_id UUID NOT NULL
                                      REFERENCES examinations(id),

                                  candidate_id UUID NOT NULL,

                                  assignment_status VARCHAR(30)
                                      NOT NULL DEFAULT 'ASSIGNED',

                                  max_attempts INTEGER NOT NULL DEFAULT 1,

                                  assigned_by UUID NOT NULL,

                                  assigned_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

                                  CONSTRAINT chk_assignment_attempts
                                      CHECK (max_attempts > 0),

                                  CONSTRAINT chk_assignment_status
                                      CHECK (
                                          assignment_status IN (
                                                                'ASSIGNED',
                                                                'CANCELLED',
                                                                'COMPLETED'
                                              )
                                          )
);
CREATE UNIQUE INDEX uq_active_exam_assignment
    ON exam_assignments (exam_id, candidate_id)
    WHERE assignment_status = 'ASSIGNED';
CREATE TABLE exam_status_history (

                                     id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                     exam_id UUID NOT NULL
                                         REFERENCES examinations(id),

                                     previous_status VARCHAR(30),

                                     new_status VARCHAR(30) NOT NULL,

                                     changed_by UUID NOT NULL,

                                     reason TEXT,

                                     changed_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE TABLE exam_audit_logs (

                                 id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                 exam_id UUID REFERENCES examinations(id),

                                 action VARCHAR(100) NOT NULL,

                                 performed_by UUID NOT NULL,

                                 old_values JSONB,

                                 new_values JSONB,

                                 correlation_id UUID,

                                 created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
CREATE TABLE outbox_events (

                               id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                               aggregate_id UUID NOT NULL,

                               event_type VARCHAR(100) NOT NULL,

                               event_version INTEGER NOT NULL DEFAULT 1,

                               payload JSONB NOT NULL,

                               correlation_id UUID,

                               created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),

                               published_at TIMESTAMPTZ,

                               retry_count INTEGER NOT NULL DEFAULT 0,

                               CONSTRAINT chk_outbox_event_version
                                   CHECK (event_version > 0),

                               CONSTRAINT chk_outbox_retry
                                   CHECK (retry_count >= 0)
);
-- Examination listing
CREATE INDEX idx_examinations_status
    ON examinations(status);

-- Examination ownership
CREATE INDEX idx_examinations_created_by
    ON examinations(created_by);

-- Organisation filtering
CREATE INDEX idx_examinations_organisation
    ON examinations(organisation_id);

-- Examination categories
CREATE INDEX idx_examinations_category
    ON examinations(category_id);

-- Section lookup
CREATE INDEX idx_exam_sections_exam
    ON exam_sections(exam_id);

-- Schedule lookup
CREATE INDEX idx_exam_schedules_exam
    ON exam_schedules(exam_id);

-- Schedule range filtering
CREATE INDEX idx_exam_schedules_time
    ON exam_schedules(start_time, end_time);

-- Candidate assignments
CREATE INDEX idx_exam_assignments_candidate
    ON exam_assignments(candidate_id);

-- Paper items
CREATE INDEX idx_exam_paper_items_snapshot
    ON exam_paper_items(snapshot_id);

-- Examination audit history
CREATE INDEX idx_exam_audit_logs_exam
    ON exam_audit_logs(exam_id, created_at DESC);

-- Pending Kafka events
CREATE INDEX idx_outbox_pending
    ON outbox_events(created_at)
    WHERE published_at IS NULL;

INSERT INTO exam_categories (
    category_code,
    category_name,
    description
)
VALUES (
           'TECH',
           'Technical Examination',
           'Technical skill assessment'
       );
INSERT INTO examinations (
    organisation_id,
    exam_code,
    exam_name,
    category_id,
    exam_type,
    exam_mode,
    duration_minutes,
    passing_marks,
    instructions,
    created_by
)
SELECT
    '11111111-1111-4111-8111-111111111111'::UUID,
    'JAVA-2026-001',
    'Java Developer Assessment',
    id,
    'OBJECTIVE',
    'ONLINE',
    90,
    40,
    'Read all questions carefully.',
    '22222222-2222-4222-8222-222222222222'::UUID
FROM exam_categories
WHERE category_code = 'TECH';