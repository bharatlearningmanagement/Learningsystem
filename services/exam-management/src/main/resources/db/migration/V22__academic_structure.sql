CREATE TABLE programme_structures (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    programme_offering_id UUID NOT NULL,
    structure_version INTEGER NOT NULL,
    total_duration_years INTEGER NOT NULL,
    total_semesters INTEGER NOT NULL,
    academic_pattern VARCHAR(20) NOT NULL DEFAULT 'SEMESTER',
    effective_from DATE,
    effective_to DATE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by UUID NOT NULL,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_programme_structures_offering
        FOREIGN KEY (programme_offering_id, organisation_id)
        REFERENCES programme_offerings (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT uq_programme_structures_id_org UNIQUE (id, organisation_id),
    CONSTRAINT uq_programme_structures_offering_version UNIQUE (organisation_id, programme_offering_id, structure_version),
    CONSTRAINT chk_programme_structures_version_no CHECK (structure_version > 0),
    CONSTRAINT chk_programme_structures_duration_years CHECK (total_duration_years BETWEEN 1 AND 12),
    CONSTRAINT chk_programme_structures_semesters CHECK (total_semesters BETWEEN 1 AND 30),
    CONSTRAINT chk_programme_structures_pattern CHECK (
        academic_pattern IN ('SEMESTER', 'ANNUAL', 'TRIMESTER', 'CUSTOM')
    ),
    CONSTRAINT chk_programme_structures_dates CHECK (
        effective_to IS NULL OR effective_from IS NULL OR effective_to >= effective_from
    ),
    CONSTRAINT chk_programme_structures_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_programme_structures_version CHECK (version >= 0)
);

CREATE INDEX idx_programme_structures_offering
    ON programme_structures (organisation_id, programme_offering_id, status, structure_version DESC);
CREATE TRIGGER trg_programme_structures_updated_at
    BEFORE UPDATE ON programme_structures
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE programme_phases (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    structure_id UUID NOT NULL,
    sequence_no INTEGER NOT NULL,
    phase_name VARCHAR(150) NOT NULL,
    qualification_id UUID,
    start_year INTEGER NOT NULL,
    end_year INTEGER NOT NULL,
    start_semester INTEGER NOT NULL,
    end_semester INTEGER NOT NULL,
    exit_qualification_allowed BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by UUID NOT NULL,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_programme_phases_structure
        FOREIGN KEY (structure_id, organisation_id)
        REFERENCES programme_structures (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT fk_programme_phases_qualification
        FOREIGN KEY (qualification_id, organisation_id)
        REFERENCES degrees (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT uq_programme_phases_id_org UNIQUE (id, organisation_id),
    CONSTRAINT uq_programme_phases_id_structure UNIQUE (id, structure_id),
    CONSTRAINT uq_programme_phases_sequence UNIQUE (structure_id, sequence_no),
    CONSTRAINT chk_programme_phases_sequence CHECK (sequence_no > 0),
    CONSTRAINT chk_programme_phases_name_not_blank CHECK (btrim(phase_name) <> ''),
    CONSTRAINT chk_programme_phases_years CHECK (start_year >= 1 AND end_year >= start_year),
    CONSTRAINT chk_programme_phases_semesters CHECK (start_semester >= 1 AND end_semester >= start_semester),
    CONSTRAINT chk_programme_phases_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_programme_phases_version CHECK (version >= 0)
);

CREATE INDEX idx_programme_phases_structure
    ON programme_phases (organisation_id, structure_id, sequence_no);
CREATE TRIGGER trg_programme_phases_updated_at
    BEFORE UPDATE ON programme_phases
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE academic_sessions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    university_id UUID NOT NULL,
    session_code VARCHAR(30) NOT NULL,
    session_name VARCHAR(150) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    is_current BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by UUID NOT NULL,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_academic_sessions_university
        FOREIGN KEY (university_id, organisation_id)
        REFERENCES universities (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT uq_academic_sessions_id_org UNIQUE (id, organisation_id),
    CONSTRAINT chk_academic_sessions_code_not_blank CHECK (btrim(session_code) <> ''),
    CONSTRAINT chk_academic_sessions_name_not_blank CHECK (btrim(session_name) <> ''),
    CONSTRAINT chk_academic_sessions_dates CHECK (end_date > start_date),
    CONSTRAINT chk_academic_sessions_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_academic_sessions_current_active CHECK (NOT is_current OR status = 'ACTIVE'),
    CONSTRAINT chk_academic_sessions_version CHECK (version >= 0)
);

CREATE UNIQUE INDEX uq_academic_sessions_uni_code
    ON academic_sessions (organisation_id, university_id, lower(session_code));
CREATE UNIQUE INDEX uq_academic_sessions_uni_current
    ON academic_sessions (organisation_id, university_id)
    WHERE is_current = TRUE;
CREATE INDEX idx_academic_sessions_uni_dates
    ON academic_sessions (organisation_id, university_id, start_date DESC, id);
CREATE TRIGGER trg_academic_sessions_updated_at
    BEFORE UPDATE ON academic_sessions
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE academic_years (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    structure_id UUID NOT NULL,
    year_number INTEGER NOT NULL,
    year_name VARCHAR(80) NOT NULL,
    phase_id UUID,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_academic_years_structure
        FOREIGN KEY (structure_id, organisation_id)
        REFERENCES programme_structures (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT fk_academic_years_phase
        FOREIGN KEY (phase_id, structure_id)
        REFERENCES programme_phases (id, structure_id) ON DELETE RESTRICT,
    CONSTRAINT uq_academic_years_id_structure UNIQUE (id, structure_id),
    CONSTRAINT uq_academic_years_structure_number UNIQUE (structure_id, year_number),
    CONSTRAINT chk_academic_years_number_positive CHECK (year_number >= 1),
    CONSTRAINT chk_academic_years_name_not_blank CHECK (btrim(year_name) <> ''),
    CONSTRAINT chk_academic_years_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE TRIGGER trg_academic_years_updated_at
    BEFORE UPDATE ON academic_years
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE semesters (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    structure_id UUID NOT NULL,
    academic_year_id UUID NOT NULL,
    academic_year_number INTEGER NOT NULL,
    semester_number INTEGER NOT NULL,
    semester_name VARCHAR(100) NOT NULL,
    phase_id UUID,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_semesters_structure
        FOREIGN KEY (structure_id, organisation_id)
        REFERENCES programme_structures (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT fk_semesters_year
        FOREIGN KEY (academic_year_id, structure_id)
        REFERENCES academic_years (id, structure_id) ON DELETE RESTRICT,
    CONSTRAINT fk_semesters_phase
        FOREIGN KEY (phase_id, structure_id)
        REFERENCES programme_phases (id, structure_id) ON DELETE RESTRICT,
    CONSTRAINT uq_semesters_id_org UNIQUE (id, organisation_id),
    CONSTRAINT uq_semesters_id_structure UNIQUE (id, structure_id),
    CONSTRAINT uq_semesters_structure_number UNIQUE (structure_id, semester_number),
    CONSTRAINT chk_semesters_year_positive CHECK (academic_year_number >= 1),
    CONSTRAINT chk_semesters_number_positive CHECK (semester_number >= 1),
    CONSTRAINT chk_semesters_name_not_blank CHECK (btrim(semester_name) <> ''),
    CONSTRAINT chk_semesters_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_semesters_structure_year
    ON semesters (organisation_id, structure_id, academic_year_number, semester_number);
CREATE TRIGGER trg_semesters_updated_at
    BEFORE UPDATE ON semesters
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

COMMENT ON TABLE programme_structures IS 'Versioned academic structure (duration, semesters, pattern) for a programme offering.';
COMMENT ON TABLE programme_phases IS 'Integrated or multi-phase qualification stages within a programme structure (e.g., B.Sc. -> M.Sc.).';
COMMENT ON TABLE academic_sessions IS 'University-scoped academic sessions (e.g., 2026-2027) supporting auto-generation.';
COMMENT ON TABLE academic_years IS 'Course years (1..N, never Year 0) derived from a programme structure.';
COMMENT ON TABLE semesters IS 'Semesters/terms belonging to a programme structure and course year, optionally linked to an integrated phase.';
