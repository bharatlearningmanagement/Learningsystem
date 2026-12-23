CREATE TABLE subjects (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    university_id UUID NOT NULL,
    subject_code VARCHAR(50) NOT NULL,
    subject_name VARCHAR(200) NOT NULL,
    description TEXT,
    subject_type VARCHAR(20) NOT NULL DEFAULT 'THEORY',
    default_credits NUMERIC(5, 2) NOT NULL DEFAULT 0,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by UUID NOT NULL,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_subjects_university
        FOREIGN KEY (university_id, organisation_id)
        REFERENCES universities (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT uq_subjects_id_org UNIQUE (id, organisation_id),
    CONSTRAINT chk_subjects_code_not_blank CHECK (btrim(subject_code) <> ''),
    CONSTRAINT chk_subjects_name_not_blank CHECK (btrim(subject_name) <> ''),
    CONSTRAINT chk_subjects_type CHECK (
        subject_type IN ('THEORY', 'PRACTICAL', 'LABORATORY', 'PROJECT', 'VIVA', 'ELECTIVE')
    ),
    CONSTRAINT chk_subjects_credits_non_negative CHECK (default_credits >= 0),
    CONSTRAINT chk_subjects_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_subjects_version CHECK (version >= 0)
);

CREATE UNIQUE INDEX uq_subjects_uni_code
    ON subjects (organisation_id, university_id, lower(subject_code));
CREATE INDEX idx_subjects_uni_type_status
    ON subjects (organisation_id, university_id, subject_type, status, lower(subject_name));
CREATE TRIGGER trg_subjects_updated_at
    BEFORE UPDATE ON subjects
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE programme_subject_mappings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    programme_structure_id UUID NOT NULL,
    semester_id UUID NOT NULL,
    subject_id UUID NOT NULL,
    subject_code_override VARCHAR(50),
    credits NUMERIC(5, 2) NOT NULL DEFAULT 0,
    is_mandatory BOOLEAN NOT NULL DEFAULT TRUE,
    mapping_version INTEGER NOT NULL DEFAULT 1,
    effective_from DATE,
    effective_to DATE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by UUID NOT NULL,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_psm_structure
        FOREIGN KEY (programme_structure_id, organisation_id)
        REFERENCES programme_structures (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT fk_psm_semester
        FOREIGN KEY (semester_id, programme_structure_id)
        REFERENCES semesters (id, structure_id) ON DELETE RESTRICT,
    CONSTRAINT fk_psm_subject
        FOREIGN KEY (subject_id, organisation_id)
        REFERENCES subjects (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT uq_psm_id_org UNIQUE (id, organisation_id),
    CONSTRAINT chk_psm_credits_non_negative CHECK (credits >= 0),
    CONSTRAINT chk_psm_mapping_version CHECK (mapping_version > 0),
    CONSTRAINT chk_psm_dates CHECK (
        effective_to IS NULL OR effective_from IS NULL OR effective_to >= effective_from
    ),
    CONSTRAINT chk_psm_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_psm_version CHECK (version >= 0)
);

CREATE UNIQUE INDEX uq_psm_active_tuple
    ON programme_subject_mappings (organisation_id, programme_structure_id, semester_id, subject_id)
    WHERE status = 'ACTIVE';

CREATE INDEX idx_psm_structure_semester
    ON programme_subject_mappings (organisation_id, programme_structure_id, semester_id, status);
CREATE INDEX idx_psm_subject
    ON programme_subject_mappings (organisation_id, subject_id, status);
CREATE TRIGGER trg_psm_updated_at
    BEFORE UPDATE ON programme_subject_mappings
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

COMMENT ON TABLE subjects IS 'Centralised University-scoped Subject Master.';
COMMENT ON TABLE programme_subject_mappings IS 'Versioned mapping of Subjects to Programme Structures and Semesters (supports mandatory/elective and phase-specific subjects).';
