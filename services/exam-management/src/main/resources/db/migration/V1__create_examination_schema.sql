CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE exam_categories (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    category_code VARCHAR(50) NOT NULL UNIQUE,
    category_name VARCHAR(150) NOT NULL,
    description TEXT,
    is_active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_exam_category_code_not_blank CHECK (btrim(category_code) <> ''),
    CONSTRAINT chk_exam_category_name_not_blank CHECK (btrim(category_name) <> '')
);

COMMENT ON TABLE exam_categories IS 'Service-owned examination categories; category codes are globally unique.';

CREATE TABLE examinations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    exam_code VARCHAR(50) NOT NULL,
    exam_name VARCHAR(255) NOT NULL,
    description TEXT,
    category_id UUID NOT NULL REFERENCES exam_categories(id) ON DELETE RESTRICT,
    exam_type VARCHAR(30) NOT NULL,
    exam_mode VARCHAR(30) NOT NULL,
    duration_minutes INTEGER NOT NULL,
    passing_marks NUMERIC(10, 2) NOT NULL DEFAULT 0,
    passing_percentage NUMERIC(5, 2),
    instructions TEXT,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    created_by UUID NOT NULL,
    approved_by UUID,
    published_by UUID,
    published_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_examinations_organisation_code UNIQUE (organisation_id, exam_code),
    CONSTRAINT chk_examinations_code_not_blank CHECK (btrim(exam_code) <> ''),
    CONSTRAINT chk_examinations_name_not_blank CHECK (btrim(exam_name) <> ''),
    CONSTRAINT chk_examinations_duration CHECK (duration_minutes > 0),
    CONSTRAINT chk_examinations_passing_marks CHECK (passing_marks >= 0),
    CONSTRAINT chk_examinations_passing_percentage CHECK (
        passing_percentage IS NULL OR passing_percentage BETWEEN 0 AND 100
    ),
    CONSTRAINT chk_examinations_type CHECK (
        exam_type IN ('OBJECTIVE', 'DESCRIPTIVE', 'MIXED', 'CODING')
    ),
    CONSTRAINT chk_examinations_mode CHECK (exam_mode IN ('ONLINE', 'OFFLINE', 'HYBRID')),
    CONSTRAINT chk_examinations_status CHECK (
        status IN (
            'DRAFT', 'READY_FOR_REVIEW', 'APPROVED', 'PUBLISHED',
            'CLOSED', 'CANCELLED', 'ARCHIVED'
        )
    ),
    CONSTRAINT chk_examinations_version CHECK (version >= 0),
    CONSTRAINT chk_examinations_publication_metadata CHECK (
        (status IN ('DRAFT', 'READY_FOR_REVIEW', 'APPROVED') AND published_at IS NULL)
        OR (status IN ('PUBLISHED', 'CLOSED', 'CANCELLED', 'ARCHIVED') AND published_at IS NOT NULL)
    )
);

COMMENT ON TABLE examinations IS 'Tenant-owned exams. References to identity-provider users and organisations are external UUIDs without cross-service foreign keys.';
COMMENT ON COLUMN examinations.version IS 'JPA optimistic-lock version; clients should submit the version used for updates.';
COMMENT ON COLUMN examinations.instructions IS 'Sanitized rich-text instructions; sanitization is performed by the application before persistence.';

CREATE TABLE exam_settings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    exam_id UUID NOT NULL UNIQUE REFERENCES examinations(id) ON DELETE RESTRICT,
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
    result_visibility VARCHAR(30) NOT NULL DEFAULT 'AFTER_PUBLICATION',
    late_entry_policy VARCHAR(30) NOT NULL DEFAULT 'DENY',
    late_entry_grace_minutes INTEGER NOT NULL DEFAULT 0,
    session_recovery_policy VARCHAR(30) NOT NULL DEFAULT 'RESUME',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_exam_settings_attempts CHECK (max_attempts > 0),
    CONSTRAINT chk_exam_settings_result_visibility CHECK (
        result_visibility IN ('AFTER_SUBMISSION', 'AFTER_PUBLICATION', 'ADMIN_ONLY')
    ),
    CONSTRAINT chk_exam_settings_late_entry_policy CHECK (
        late_entry_policy IN ('ALLOW', 'ALLOW_WITH_GRACE', 'DENY')
    ),
    CONSTRAINT chk_exam_settings_late_entry_grace CHECK (late_entry_grace_minutes >= 0),
    CONSTRAINT chk_exam_settings_late_entry_grace_policy CHECK (
        (late_entry_policy = 'ALLOW_WITH_GRACE' AND late_entry_grace_minutes > 0)
        OR (late_entry_policy <> 'ALLOW_WITH_GRACE' AND late_entry_grace_minutes = 0)
    ),
    CONSTRAINT chk_exam_settings_recovery_policy CHECK (
        session_recovery_policy IN ('RESUME', 'RESTART', 'DENY')
    )
);

COMMENT ON TABLE exam_settings IS 'Exam configuration kept separate from examination metadata; changes after publication require a revision workflow.';

CREATE TABLE exam_sections (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    exam_id UUID NOT NULL REFERENCES examinations(id) ON DELETE RESTRICT,
    section_name VARCHAR(255) NOT NULL,
    description TEXT,
    sequence_no INTEGER NOT NULL,
    duration_minutes INTEGER,
    negative_marking BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_exam_sections_sequence UNIQUE (exam_id, sequence_no)
        DEFERRABLE INITIALLY DEFERRED,
    CONSTRAINT uq_exam_sections_id_exam UNIQUE (id, exam_id),
    CONSTRAINT chk_exam_sections_name_not_blank CHECK (btrim(section_name) <> ''),
    CONSTRAINT chk_exam_sections_sequence CHECK (sequence_no > 0),
    CONSTRAINT chk_exam_sections_duration CHECK (duration_minutes IS NULL OR duration_minutes > 0)
);

COMMENT ON TABLE exam_sections IS 'Ordered sections. Marks and question counts are derived from paper items rather than stored redundantly.';

CREATE TABLE exam_section_rules (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    section_id UUID NOT NULL REFERENCES exam_sections(id) ON DELETE RESTRICT,
    selection_mode VARCHAR(20) NOT NULL DEFAULT 'MANUAL',
    target_question_count INTEGER NOT NULL DEFAULT 0,
    filter_criteria JSONB NOT NULL DEFAULT '{}'::JSONB,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_exam_section_rules_mode CHECK (selection_mode IN ('MANUAL', 'AUTOMATIC')),
    CONSTRAINT chk_exam_section_rules_target CHECK (target_question_count >= 0),
    CONSTRAINT chk_exam_section_rules_criteria_object CHECK (jsonb_typeof(filter_criteria) = 'object')
);

COMMENT ON TABLE exam_section_rules IS 'Question-selection criteria, including difficulty, category and question-type filters supplied by the Question Bank integration.';

CREATE TABLE exam_paper_snapshots (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    exam_id UUID NOT NULL REFERENCES examinations(id) ON DELETE RESTRICT,
    version_no INTEGER NOT NULL,
    content_hash VARCHAR(128) NOT NULL,
    selection_criteria JSONB NOT NULL DEFAULT '{}'::JSONB,
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    created_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at TIMESTAMPTZ,
    CONSTRAINT uq_exam_paper_snapshots_version UNIQUE (exam_id, version_no),
    CONSTRAINT uq_exam_paper_snapshots_id_exam UNIQUE (id, exam_id),
    CONSTRAINT chk_exam_paper_snapshots_version CHECK (version_no > 0),
    CONSTRAINT chk_exam_paper_snapshots_hash_not_blank CHECK (btrim(content_hash) <> ''),
    CONSTRAINT chk_exam_paper_snapshots_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'RETIRED')),
    CONSTRAINT chk_exam_paper_snapshots_publication CHECK (
        (status = 'DRAFT' AND published_at IS NULL)
        OR (status IN ('PUBLISHED', 'RETIRED') AND published_at IS NOT NULL)
    ),
    CONSTRAINT chk_exam_paper_snapshots_criteria_object CHECK (
        jsonb_typeof(selection_criteria) = 'object'
    )
);

COMMENT ON TABLE exam_paper_snapshots IS 'Versioned paper metadata. Published paper item content is immutable; external question-version UUIDs are references only.';

CREATE TABLE exam_paper_items (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    snapshot_id UUID NOT NULL,
    exam_id UUID NOT NULL,
    section_id UUID NOT NULL,
    question_version_id UUID NOT NULL,
    question_sequence INTEGER NOT NULL,
    difficulty VARCHAR(10),
    question_type VARCHAR(30),
    marks NUMERIC(10, 2) NOT NULL,
    negative_marks NUMERIC(10, 2) NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_exam_paper_items_snapshot_exam FOREIGN KEY (snapshot_id, exam_id)
        REFERENCES exam_paper_snapshots(id, exam_id) ON DELETE RESTRICT,
    CONSTRAINT fk_exam_paper_items_section_exam FOREIGN KEY (section_id, exam_id)
        REFERENCES exam_sections(id, exam_id) ON DELETE RESTRICT,
    CONSTRAINT uq_exam_paper_items_sequence UNIQUE (snapshot_id, section_id, question_sequence),
    CONSTRAINT uq_exam_paper_items_question UNIQUE (snapshot_id, question_version_id),
    CONSTRAINT chk_exam_paper_items_sequence CHECK (question_sequence > 0),
    CONSTRAINT chk_exam_paper_items_marks CHECK (marks > 0),
    CONSTRAINT chk_exam_paper_items_negative_marks CHECK (negative_marks >= 0),
    CONSTRAINT chk_exam_paper_items_difficulty CHECK (
        difficulty IS NULL OR difficulty IN ('EASY', 'MEDIUM', 'HARD')
    )
);

COMMENT ON TABLE exam_paper_items IS 'Exact immutable question-version references for a snapshot; answer keys are never stored or returned by this service.';
COMMENT ON COLUMN exam_paper_items.question_version_id IS 'External Question Bank reference; deliberately has no foreign key to another service.';

ALTER TABLE examinations
    ADD COLUMN published_paper_snapshot_id UUID,
    ADD CONSTRAINT fk_examinations_published_snapshot
        FOREIGN KEY (published_paper_snapshot_id, id)
        REFERENCES exam_paper_snapshots(id, exam_id)
        ON DELETE RESTRICT,
    ADD CONSTRAINT chk_examinations_published_snapshot CHECK (
        (status IN ('PUBLISHED', 'CLOSED', 'CANCELLED', 'ARCHIVED')
            AND published_paper_snapshot_id IS NOT NULL)
        OR (status IN ('DRAFT', 'READY_FOR_REVIEW', 'APPROVED')
            AND published_paper_snapshot_id IS NULL)
    );

CREATE TABLE exam_schedules (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    exam_id UUID NOT NULL REFERENCES examinations(id) ON DELETE RESTRICT,
    start_time TIMESTAMPTZ NOT NULL,
    end_time TIMESTAMPTZ NOT NULL,
    time_zone VARCHAR(80) NOT NULL DEFAULT 'UTC',
    late_entry_allowed BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(30) NOT NULL DEFAULT 'SCHEDULED',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_exam_schedules_time CHECK (end_time > start_time),
    CONSTRAINT chk_exam_schedules_timezone_not_blank CHECK (btrim(time_zone) <> ''),
    CONSTRAINT chk_exam_schedules_status CHECK (status IN ('SCHEDULED', 'CANCELLED', 'COMPLETED')),
    CONSTRAINT ex_exam_schedules_no_overlap EXCLUDE USING GIST (
        exam_id WITH =,
        tstzrange(start_time, end_time, '[)') WITH &&
    ) WHERE (status = 'SCHEDULED')
);

COMMENT ON TABLE exam_schedules IS 'Exam schedules use absolute instants (TIMESTAMPTZ); the named zone is retained for presentation and recurrence policy.';
COMMENT ON CONSTRAINT ex_exam_schedules_no_overlap ON exam_schedules IS 'Disallows overlapping active schedules for a single exam; adjacent half-open intervals are permitted.';

CREATE TABLE exam_assignments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    exam_id UUID NOT NULL REFERENCES examinations(id) ON DELETE RESTRICT,
    candidate_id UUID NOT NULL,
    assignment_status VARCHAR(30) NOT NULL DEFAULT 'ASSIGNED',
    max_attempts INTEGER NOT NULL DEFAULT 1,
    assigned_by UUID NOT NULL,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_exam_assignments_attempts CHECK (max_attempts > 0),
    CONSTRAINT chk_exam_assignments_status CHECK (
        assignment_status IN ('ASSIGNED', 'CANCELLED', 'COMPLETED')
    )
);

COMMENT ON COLUMN exam_assignments.candidate_id IS 'External User Service reference; deliberately has no cross-service foreign key.';

CREATE UNIQUE INDEX uq_exam_assignments_active_candidate
    ON exam_assignments (exam_id, candidate_id)
    WHERE assignment_status = 'ASSIGNED';

CREATE TABLE exam_assignment_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    assignment_id UUID NOT NULL REFERENCES exam_assignments(id) ON DELETE RESTRICT,
    previous_status VARCHAR(30),
    new_status VARCHAR(30) NOT NULL,
    changed_by UUID NOT NULL,
    reason TEXT,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_exam_assignment_history_status CHECK (
        new_status IN ('ASSIGNED', 'CANCELLED', 'COMPLETED')
        AND (previous_status IS NULL OR previous_status IN ('ASSIGNED', 'CANCELLED', 'COMPLETED'))
    )
);

CREATE TABLE exam_status_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    exam_id UUID NOT NULL REFERENCES examinations(id) ON DELETE RESTRICT,
    previous_status VARCHAR(30),
    new_status VARCHAR(30) NOT NULL,
    changed_by UUID NOT NULL,
    reason TEXT,
    changed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_exam_status_history_new CHECK (
        new_status IN (
            'DRAFT', 'READY_FOR_REVIEW', 'APPROVED', 'PUBLISHED',
            'CLOSED', 'CANCELLED', 'ARCHIVED'
        )
    ),
    CONSTRAINT chk_exam_status_history_previous CHECK (
        previous_status IS NULL OR previous_status IN (
            'DRAFT', 'READY_FOR_REVIEW', 'APPROVED', 'PUBLISHED',
            'CLOSED', 'CANCELLED', 'ARCHIVED'
        )
    )
);

CREATE TABLE exam_audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    exam_id UUID REFERENCES examinations(id) ON DELETE RESTRICT,
    action VARCHAR(100) NOT NULL,
    performed_by UUID NOT NULL,
    old_values JSONB,
    new_values JSONB,
    correlation_id UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_exam_audit_action_not_blank CHECK (btrim(action) <> ''),
    CONSTRAINT chk_exam_audit_old_values_object CHECK (
        old_values IS NULL OR jsonb_typeof(old_values) = 'object'
    ),
    CONSTRAINT chk_exam_audit_new_values_object CHECK (
        new_values IS NULL OR jsonb_typeof(new_values) = 'object'
    )
);

COMMENT ON TABLE exam_audit_logs IS 'Administrative audit trail. JSONB is limited to before/after change documents and event payloads.';

CREATE TABLE outbox_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    aggregate_id UUID NOT NULL,
    event_type VARCHAR(100) NOT NULL,
    event_version INTEGER NOT NULL DEFAULT 1,
    payload JSONB NOT NULL,
    correlation_id UUID NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_at TIMESTAMPTZ,
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    locked_until TIMESTAMPTZ,
    retry_count INTEGER NOT NULL DEFAULT 0,
    event_status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    last_error TEXT,
    CONSTRAINT chk_outbox_event_type_not_blank CHECK (btrim(event_type) <> ''),
    CONSTRAINT chk_outbox_event_version CHECK (event_version > 0),
    CONSTRAINT chk_outbox_retry_count CHECK (retry_count >= 0),
    CONSTRAINT chk_outbox_event_status CHECK (
        event_status IN ('PENDING', 'PROCESSING', 'PUBLISHED', 'DEAD')
    ),
    CONSTRAINT chk_outbox_payload_object CHECK (jsonb_typeof(payload) = 'object'),
    CONSTRAINT chk_outbox_publication_timestamp CHECK (
        (event_status = 'PUBLISHED' AND published_at IS NOT NULL)
        OR (event_status <> 'PUBLISHED' AND published_at IS NULL)
    )
);

COMMENT ON TABLE outbox_events IS 'Transactional outbox for asynchronously publishing versioned domain events to Kafka.';

CREATE INDEX idx_examinations_status_updated ON examinations (status, updated_at DESC);
CREATE INDEX idx_examinations_organisation_created ON examinations (organisation_id, created_at DESC);
CREATE INDEX idx_examinations_category ON examinations (category_id);
CREATE INDEX idx_examinations_created_by ON examinations (created_by);
CREATE INDEX idx_exam_sections_exam_sequence ON exam_sections (exam_id, sequence_no);
CREATE INDEX idx_exam_section_rules_section ON exam_section_rules (section_id);
CREATE INDEX idx_exam_paper_snapshots_exam_status ON exam_paper_snapshots (exam_id, status, version_no DESC);
CREATE INDEX idx_exam_paper_items_snapshot_section ON exam_paper_items (snapshot_id, section_id, question_sequence);
CREATE INDEX idx_exam_paper_items_question_version ON exam_paper_items (question_version_id);
CREATE INDEX idx_exam_schedules_exam_start ON exam_schedules (exam_id, start_time);
CREATE INDEX idx_exam_schedules_start_end ON exam_schedules (start_time, end_time);
CREATE INDEX idx_exam_assignments_candidate_status ON exam_assignments (candidate_id, assignment_status);
CREATE INDEX idx_exam_assignment_history_assignment_time ON exam_assignment_history (assignment_id, changed_at DESC);
CREATE INDEX idx_exam_status_history_exam_time ON exam_status_history (exam_id, changed_at DESC);
CREATE INDEX idx_exam_audit_logs_exam_time ON exam_audit_logs (exam_id, created_at DESC);
CREATE INDEX idx_outbox_pending_delivery ON outbox_events (next_attempt_at, created_at)
    WHERE event_status IN ('PENDING', 'PROCESSING');

CREATE VIEW exam_section_paper_totals AS
SELECT
    section.id AS section_id,
    section.exam_id,
    COALESCE(SUM(item.marks), 0)::NUMERIC(10, 2) AS total_marks,
    COUNT(item.id)::INTEGER AS question_count
FROM exam_sections section
LEFT JOIN examinations exam
    ON exam.id = section.exam_id
LEFT JOIN exam_paper_items item
    ON item.section_id = section.id
   AND item.snapshot_id = exam.published_paper_snapshot_id
GROUP BY section.id, section.exam_id;

COMMENT ON VIEW exam_section_paper_totals IS 'Derived section totals from the currently published immutable paper snapshot.';

CREATE FUNCTION prevent_published_exam_content_changes()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF OLD.status IN ('PUBLISHED', 'CLOSED', 'CANCELLED', 'ARCHIVED')
       AND ROW(
           OLD.organisation_id, OLD.exam_code, OLD.exam_name, OLD.description,
           OLD.category_id, OLD.exam_type, OLD.exam_mode, OLD.duration_minutes,
           OLD.passing_marks, OLD.passing_percentage, OLD.instructions, OLD.created_by
       ) IS DISTINCT FROM ROW(
           NEW.organisation_id, NEW.exam_code, NEW.exam_name, NEW.description,
           NEW.category_id, NEW.exam_type, NEW.exam_mode, NEW.duration_minutes,
           NEW.passing_marks, NEW.passing_percentage, NEW.instructions, NEW.created_by
       ) THEN
        RAISE EXCEPTION 'Published examination content is immutable; create a revision'
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_examinations_published_content_immutable
    BEFORE UPDATE ON examinations
    FOR EACH ROW
    EXECUTE FUNCTION prevent_published_exam_content_changes();

CREATE FUNCTION prevent_published_exam_configuration_changes()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    target_exam_id UUID;
    target_section_id UUID;
    exam_lifecycle_status VARCHAR(30);
BEGIN
    IF TG_TABLE_NAME = 'exam_section_rules' THEN
        IF TG_OP = 'UPDATE' AND OLD.section_id IS DISTINCT FROM NEW.section_id THEN
            RAISE EXCEPTION 'Section rules cannot be moved between sections'
                USING ERRCODE = 'check_violation';
        END IF;
        IF TG_OP = 'DELETE' THEN
            target_section_id := OLD.section_id;
        ELSE
            target_section_id := NEW.section_id;
        END IF;
        SELECT exam_id INTO target_exam_id
        FROM exam_sections
        WHERE id = target_section_id;
    ELSE
        IF TG_OP = 'UPDATE' AND OLD.exam_id IS DISTINCT FROM NEW.exam_id THEN
            RAISE EXCEPTION 'Examination configuration cannot be moved between examinations'
                USING ERRCODE = 'check_violation';
        END IF;
        IF TG_OP = 'DELETE' THEN
            target_exam_id := OLD.exam_id;
        ELSE
            target_exam_id := NEW.exam_id;
        END IF;
    END IF;

    SELECT status INTO exam_lifecycle_status
    FROM examinations
    WHERE id = target_exam_id
    FOR UPDATE;

    IF exam_lifecycle_status IN ('PUBLISHED', 'CLOSED', 'CANCELLED', 'ARCHIVED') THEN
        RAISE EXCEPTION 'Published examination configuration is immutable; create a revision'
            USING ERRCODE = 'check_violation';
    END IF;

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_exam_settings_published_immutable
    BEFORE INSERT OR UPDATE OR DELETE ON exam_settings
    FOR EACH ROW
    EXECUTE FUNCTION prevent_published_exam_configuration_changes();

CREATE TRIGGER trg_exam_sections_published_immutable
    BEFORE INSERT OR UPDATE OR DELETE ON exam_sections
    FOR EACH ROW
    EXECUTE FUNCTION prevent_published_exam_configuration_changes();

CREATE TRIGGER trg_exam_section_rules_published_immutable
    BEFORE INSERT OR UPDATE OR DELETE ON exam_section_rules
    FOR EACH ROW
    EXECUTE FUNCTION prevent_published_exam_configuration_changes();

CREATE FUNCTION enforce_paper_snapshot_immutability()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    snapshot_status VARCHAR(30);
BEGIN
    IF TG_OP = 'INSERT' THEN
        SELECT status INTO snapshot_status
        FROM exam_paper_snapshots
        WHERE id = NEW.snapshot_id
        FOR UPDATE;
    ELSE
        IF TG_OP = 'UPDATE' AND (
            OLD.snapshot_id IS DISTINCT FROM NEW.snapshot_id
            OR OLD.exam_id IS DISTINCT FROM NEW.exam_id
        ) THEN
            RAISE EXCEPTION 'Paper items cannot be moved between snapshots'
                USING ERRCODE = 'check_violation';
        END IF;

        SELECT status INTO snapshot_status
        FROM exam_paper_snapshots
        WHERE id = OLD.snapshot_id
        FOR UPDATE;
    END IF;

    IF snapshot_status IS DISTINCT FROM 'DRAFT' THEN
        RAISE EXCEPTION 'Only draft paper snapshots can be modified'
            USING ERRCODE = 'check_violation';
    END IF;

    IF TG_OP = 'DELETE' THEN
        RETURN OLD;
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_exam_paper_items_snapshot_immutable
    BEFORE INSERT OR UPDATE OR DELETE ON exam_paper_items
    FOR EACH ROW
    EXECUTE FUNCTION enforce_paper_snapshot_immutability();

CREATE FUNCTION enforce_paper_snapshot_state()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF TG_OP = 'DELETE' THEN
        IF OLD.status <> 'DRAFT' THEN
            RAISE EXCEPTION 'Published paper snapshots cannot be deleted'
                USING ERRCODE = 'check_violation';
        END IF;
        RETURN OLD;
    END IF;

    IF OLD.status = 'DRAFT' AND NEW.status NOT IN ('DRAFT', 'PUBLISHED') THEN
        RAISE EXCEPTION 'A draft paper can only remain a draft or be published'
            USING ERRCODE = 'check_violation';
    ELSIF OLD.status = 'PUBLISHED' AND NEW.status NOT IN ('PUBLISHED', 'RETIRED') THEN
        RAISE EXCEPTION 'A published paper can only remain published or be retired'
            USING ERRCODE = 'check_violation';
    ELSIF OLD.status = 'RETIRED' AND NEW.status <> 'RETIRED' THEN
        RAISE EXCEPTION 'A retired paper snapshot is immutable'
            USING ERRCODE = 'check_violation';
    END IF;

    IF OLD.status = 'DRAFT' AND NEW.status = 'PUBLISHED'
       AND ROW(
           OLD.exam_id, OLD.version_no, OLD.selection_criteria,
           OLD.created_by, OLD.created_at
       ) IS DISTINCT FROM ROW(
           NEW.exam_id, NEW.version_no, NEW.selection_criteria,
           NEW.created_by, NEW.created_at
       ) THEN
        RAISE EXCEPTION 'Paper metadata cannot be changed while publishing'
            USING ERRCODE = 'check_violation';
    END IF;

    IF OLD.status <> 'DRAFT'
       AND ROW(
           OLD.exam_id, OLD.version_no, OLD.content_hash, OLD.selection_criteria,
           OLD.created_by, OLD.created_at, OLD.published_at
       ) IS DISTINCT FROM ROW(
           NEW.exam_id, NEW.version_no, NEW.content_hash, NEW.selection_criteria,
           NEW.created_by, NEW.created_at, NEW.published_at
       ) THEN
        RAISE EXCEPTION 'Published paper snapshot content is immutable'
            USING ERRCODE = 'check_violation';
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_exam_paper_snapshots_immutable
    BEFORE UPDATE OR DELETE ON exam_paper_snapshots
    FOR EACH ROW
    EXECUTE FUNCTION enforce_paper_snapshot_state();

CREATE FUNCTION set_updated_at()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    NEW.updated_at := CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_exam_categories_updated_at
    BEFORE UPDATE ON exam_categories
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_examinations_updated_at
    BEFORE UPDATE ON examinations
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_exam_settings_updated_at
    BEFORE UPDATE ON exam_settings
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_exam_sections_updated_at
    BEFORE UPDATE ON exam_sections
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_exam_section_rules_updated_at
    BEFORE UPDATE ON exam_section_rules
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();
CREATE TRIGGER trg_exam_schedules_updated_at
    BEFORE UPDATE ON exam_schedules
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE FUNCTION prevent_history_mutation()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    RAISE EXCEPTION 'History and audit records are append-only'
        USING ERRCODE = 'check_violation';
END;
$$;

CREATE TRIGGER trg_exam_assignment_history_append_only
    BEFORE UPDATE OR DELETE ON exam_assignment_history
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();
CREATE TRIGGER trg_exam_status_history_append_only
    BEFORE UPDATE OR DELETE ON exam_status_history
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();
CREATE TRIGGER trg_exam_audit_logs_append_only
    BEFORE UPDATE OR DELETE ON exam_audit_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();
