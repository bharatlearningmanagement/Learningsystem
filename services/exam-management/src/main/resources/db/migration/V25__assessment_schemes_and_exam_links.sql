CREATE SEQUENCE IF NOT EXISTS examination_code_seq START 1;

CREATE TABLE assessment_schemes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    programme_structure_id UUID NOT NULL,
    programme_subject_mapping_id UUID NOT NULL,
    scheme_version INTEGER NOT NULL DEFAULT 1,
    maximum_marks NUMERIC(10, 2) NOT NULL,
    passing_marks NUMERIC(10, 2) NOT NULL,
    theory_marks NUMERIC(10, 2) NOT NULL DEFAULT 0,
    practical_marks NUMERIC(10, 2) NOT NULL DEFAULT 0,
    internal_marks NUMERIC(10, 2) NOT NULL DEFAULT 0,
    external_marks NUMERIC(10, 2) NOT NULL DEFAULT 0,
    effective_from DATE,
    effective_to DATE,
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    approved_by UUID,
    approved_at TIMESTAMPTZ,
    created_by UUID NOT NULL,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_assessment_schemes_structure
        FOREIGN KEY (programme_structure_id, organisation_id)
        REFERENCES programme_structures (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT fk_assessment_schemes_mapping
        FOREIGN KEY (programme_subject_mapping_id, organisation_id)
        REFERENCES programme_subject_mappings (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT uq_assessment_schemes_id_org UNIQUE (id, organisation_id),
    CONSTRAINT uq_assessment_schemes_mapping_version UNIQUE (organisation_id, programme_subject_mapping_id, scheme_version),
    CONSTRAINT chk_assessment_schemes_version_no CHECK (scheme_version > 0),
    CONSTRAINT chk_assessment_schemes_marks_non_negative CHECK (
        maximum_marks > 0
        AND passing_marks >= 0
        AND passing_marks <= maximum_marks
        AND theory_marks >= 0
        AND practical_marks >= 0
        AND internal_marks >= 0
        AND external_marks >= 0
    ),
    CONSTRAINT chk_assessment_schemes_component_sum CHECK (
        (theory_marks + practical_marks + internal_marks + external_marks) = maximum_marks
    ),
    CONSTRAINT chk_assessment_schemes_dates CHECK (
        effective_to IS NULL OR effective_from IS NULL OR effective_to >= effective_from
    ),
    CONSTRAINT chk_assessment_schemes_status CHECK (status IN ('DRAFT', 'APPROVED', 'RETIRED')),
    CONSTRAINT chk_assessment_schemes_version CHECK (version >= 0)
);

CREATE INDEX idx_assessment_schemes_mapping
    ON assessment_schemes (organisation_id, programme_subject_mapping_id, status, scheme_version DESC);

CREATE TRIGGER trg_assessment_schemes_updated_at
    BEFORE UPDATE ON assessment_schemes
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- Additive academic master links on existing examinations table (nullable for backward compatibility)
ALTER TABLE examinations
    ADD COLUMN university_id UUID,
    ADD COLUMN department_id UUID,
    ADD COLUMN academic_session_id UUID,
    ADD COLUMN programme_offering_id UUID,
    ADD COLUMN programme_structure_id UUID,
    ADD COLUMN semester_id UUID,
    ADD COLUMN programme_subject_mapping_id UUID,
    ADD COLUMN assessment_scheme_id UUID,
    ADD COLUMN paper_type VARCHAR(40),
    ADD COLUMN maximum_marks NUMERIC(10, 2);

ALTER TABLE examinations
    ADD CONSTRAINT fk_exams_university
        FOREIGN KEY (university_id, organisation_id) REFERENCES universities (id, organisation_id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_exams_department
        FOREIGN KEY (department_id, organisation_id) REFERENCES academic_departments (id, organisation_id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_exams_session
        FOREIGN KEY (academic_session_id, organisation_id) REFERENCES academic_sessions (id, organisation_id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_exams_offering
        FOREIGN KEY (programme_offering_id, organisation_id) REFERENCES programme_offerings (id, organisation_id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_exams_structure
        FOREIGN KEY (programme_structure_id, organisation_id) REFERENCES programme_structures (id, organisation_id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_exams_semester
        FOREIGN KEY (semester_id, organisation_id) REFERENCES semesters (id, organisation_id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_exams_psm
        FOREIGN KEY (programme_subject_mapping_id, organisation_id) REFERENCES programme_subject_mappings (id, organisation_id) ON DELETE RESTRICT,
    ADD CONSTRAINT fk_exams_assessment_scheme
        FOREIGN KEY (assessment_scheme_id, organisation_id) REFERENCES assessment_schemes (id, organisation_id) ON DELETE RESTRICT,
    ADD CONSTRAINT chk_exams_max_marks_positive CHECK (maximum_marks IS NULL OR maximum_marks > 0);

CREATE INDEX idx_exams_academic_lookup
    ON examinations (organisation_id, university_id, academic_session_id, programme_structure_id, semester_id);

COMMENT ON TABLE assessment_schemes IS 'Versioned marks configuration (theory + practical + internal + external == maximum_marks) per programme-subject mapping.';
