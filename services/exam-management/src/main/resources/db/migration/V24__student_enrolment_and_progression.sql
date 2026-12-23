CREATE SEQUENCE IF NOT EXISTS student_enrolment_code_seq START 1;

CREATE TABLE student_enrolments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    student_id UUID NOT NULL,
    enrolment_code VARCHAR(60) NOT NULL,
    university_id UUID NOT NULL,
    programme_offering_id UUID NOT NULL,
    programme_structure_id UUID NOT NULL,
    admission_session_id UUID NOT NULL,
    admission_date DATE NOT NULL,
    current_academic_year INTEGER NOT NULL,
    current_semester_id UUID NOT NULL,
    expected_completion_date DATE,
    backlog_count INTEGER NOT NULL DEFAULT 0,
    enrolment_status VARCHAR(25) NOT NULL DEFAULT 'ACTIVE',
    created_by UUID NOT NULL,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_student_enrolments_university
        FOREIGN KEY (university_id, organisation_id)
        REFERENCES universities (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT fk_student_enrolments_offering
        FOREIGN KEY (programme_offering_id, organisation_id)
        REFERENCES programme_offerings (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT fk_student_enrolments_structure
        FOREIGN KEY (programme_structure_id, organisation_id)
        REFERENCES programme_structures (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT fk_student_enrolments_session
        FOREIGN KEY (admission_session_id, organisation_id)
        REFERENCES academic_sessions (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT fk_student_enrolments_semester
        FOREIGN KEY (current_semester_id, programme_structure_id)
        REFERENCES semesters (id, structure_id) ON DELETE RESTRICT,
    CONSTRAINT uq_student_enrolments_id_org UNIQUE (id, organisation_id),
    CONSTRAINT uq_student_enrolments_code UNIQUE (organisation_id, enrolment_code),
    CONSTRAINT chk_student_enrolments_code_not_blank CHECK (btrim(enrolment_code) <> ''),
    CONSTRAINT chk_student_enrolments_year_positive CHECK (current_academic_year >= 1),
    CONSTRAINT chk_student_enrolments_backlogs_non_negative CHECK (backlog_count >= 0),
    CONSTRAINT chk_student_enrolments_status CHECK (
        enrolment_status IN ('ACTIVE', 'COMPLETED', 'SUSPENDED', 'WITHDRAWN', 'ON_HOLD')
    ),
    CONSTRAINT chk_student_enrolments_dates CHECK (
        expected_completion_date IS NULL OR expected_completion_date >= admission_date
    ),
    CONSTRAINT chk_student_enrolments_version CHECK (version >= 0)
);

CREATE UNIQUE INDEX uq_student_enrolments_active_offering
    ON student_enrolments (organisation_id, student_id, programme_offering_id)
    WHERE enrolment_status IN ('ACTIVE', 'SUSPENDED', 'ON_HOLD');

CREATE INDEX idx_student_enrolments_student
    ON student_enrolments (organisation_id, student_id, created_at DESC);
CREATE INDEX idx_student_enrolments_structure_sem
    ON student_enrolments (organisation_id, programme_structure_id, current_semester_id, enrolment_status);

CREATE TRIGGER trg_student_enrolments_updated_at
    BEFORE UPDATE ON student_enrolments
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE student_academic_progression (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    enrolment_id UUID NOT NULL,
    academic_session_id UUID NOT NULL,
    from_academic_year INTEGER,
    from_semester_id UUID,
    to_academic_year INTEGER NOT NULL,
    to_semester_id UUID NOT NULL,
    action VARCHAR(30) NOT NULL,
    backlog_count INTEGER NOT NULL DEFAULT 0,
    remarks VARCHAR(1000),
    actor_id UUID NOT NULL,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_sap_enrolment
        FOREIGN KEY (enrolment_id, organisation_id)
        REFERENCES student_enrolments (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT fk_sap_session
        FOREIGN KEY (academic_session_id, organisation_id)
        REFERENCES academic_sessions (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT chk_sap_action CHECK (
        action IN ('ADMITTED', 'PROMOTED', 'BACKLOG_UPDATED', 'COMPLETED', 'SUSPENDED', 'REINSTATED', 'WITHDRAWN')
    ),
    CONSTRAINT chk_sap_to_year_positive CHECK (to_academic_year >= 1),
    CONSTRAINT chk_sap_backlogs_non_negative CHECK (backlog_count >= 0)
);

CREATE INDEX idx_sap_enrolment_history
    ON student_academic_progression (organisation_id, enrolment_id, occurred_at DESC, id);

CREATE TRIGGER trg_student_academic_progression_append_only
    BEFORE UPDATE OR DELETE ON student_academic_progression
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();

COMMENT ON TABLE student_enrolments IS 'Canonical student enrolments referencing approved academic master IDs (no duplicate programme/semester names).';
COMMENT ON TABLE student_academic_progression IS 'Append-only semester promotion, backlog, and completion history for student enrolments.';
