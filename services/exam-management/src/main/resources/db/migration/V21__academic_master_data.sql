CREATE TABLE academic_departments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    university_id UUID NOT NULL,
    code VARCHAR(50) NOT NULL,
    name VARCHAR(200) NOT NULL,
    description TEXT,
    external_department_id UUID,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by UUID NOT NULL,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_academic_departments_university
        FOREIGN KEY (university_id, organisation_id)
        REFERENCES universities (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT uq_academic_departments_id_org_uni UNIQUE (id, organisation_id, university_id),
    CONSTRAINT uq_academic_departments_id_org UNIQUE (id, organisation_id),
    CONSTRAINT chk_academic_departments_code_not_blank CHECK (btrim(code) <> ''),
    CONSTRAINT chk_academic_departments_name_not_blank CHECK (btrim(name) <> ''),
    CONSTRAINT chk_academic_departments_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_academic_departments_version CHECK (version >= 0)
);

CREATE UNIQUE INDEX uq_academic_departments_uni_code
    ON academic_departments (organisation_id, university_id, lower(code));
CREATE INDEX idx_academic_departments_uni_status
    ON academic_departments (organisation_id, university_id, status, lower(name));
CREATE TRIGGER trg_academic_departments_updated_at
    BEFORE UPDATE ON academic_departments
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE programme_types (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    code VARCHAR(50) NOT NULL,
    name VARCHAR(150) NOT NULL,
    description TEXT,
    is_integrated BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by UUID NOT NULL,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_programme_types_id_org UNIQUE (id, organisation_id),
    CONSTRAINT chk_programme_types_code_not_blank CHECK (btrim(code) <> ''),
    CONSTRAINT chk_programme_types_name_not_blank CHECK (btrim(name) <> ''),
    CONSTRAINT chk_programme_types_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_programme_types_version CHECK (version >= 0)
);

CREATE UNIQUE INDEX uq_programme_types_org_code
    ON programme_types (organisation_id, lower(code));
CREATE TRIGGER trg_programme_types_updated_at
    BEFORE UPDATE ON programme_types
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE degrees (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    code VARCHAR(50) NOT NULL,
    name VARCHAR(200) NOT NULL,
    degree_level VARCHAR(40) NOT NULL,
    description TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by UUID NOT NULL,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_degrees_id_org UNIQUE (id, organisation_id),
    CONSTRAINT chk_degrees_code_not_blank CHECK (btrim(code) <> ''),
    CONSTRAINT chk_degrees_name_not_blank CHECK (btrim(name) <> ''),
    CONSTRAINT chk_degrees_level CHECK (
        degree_level IN ('CERTIFICATE', 'DIPLOMA', 'UNDERGRADUATE', 'POSTGRADUATE', 'INTEGRATED', 'DOCTORAL', 'OTHER')
    ),
    CONSTRAINT chk_degrees_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_degrees_version CHECK (version >= 0)
);

CREATE UNIQUE INDEX uq_degrees_org_code
    ON degrees (organisation_id, lower(code));
CREATE INDEX idx_degrees_org_level_status
    ON degrees (organisation_id, degree_level, status, lower(name));
CREATE TRIGGER trg_degrees_updated_at
    BEFORE UPDATE ON degrees
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE programmes (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    degree_id UUID NOT NULL,
    programme_type_id UUID NOT NULL,
    code VARCHAR(50) NOT NULL,
    name VARCHAR(200) NOT NULL,
    description TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by UUID NOT NULL,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_programmes_degree
        FOREIGN KEY (degree_id, organisation_id)
        REFERENCES degrees (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT fk_programmes_type
        FOREIGN KEY (programme_type_id, organisation_id)
        REFERENCES programme_types (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT uq_programmes_id_org UNIQUE (id, organisation_id),
    CONSTRAINT chk_programmes_code_not_blank CHECK (btrim(code) <> ''),
    CONSTRAINT chk_programmes_name_not_blank CHECK (btrim(name) <> ''),
    CONSTRAINT chk_programmes_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_programmes_version CHECK (version >= 0)
);

CREATE UNIQUE INDEX uq_programmes_org_code
    ON programmes (organisation_id, lower(code));
CREATE INDEX idx_programmes_degree_status
    ON programmes (organisation_id, degree_id, status, lower(name));
CREATE TRIGGER trg_programmes_updated_at
    BEFORE UPDATE ON programmes
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE specialisations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    code VARCHAR(50) NOT NULL,
    name VARCHAR(200) NOT NULL,
    description TEXT,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by UUID NOT NULL,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_specialisations_id_org UNIQUE (id, organisation_id),
    CONSTRAINT chk_specialisations_code_not_blank CHECK (btrim(code) <> ''),
    CONSTRAINT chk_specialisations_name_not_blank CHECK (btrim(name) <> ''),
    CONSTRAINT chk_specialisations_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_specialisations_version CHECK (version >= 0)
);

CREATE UNIQUE INDEX uq_specialisations_org_code
    ON specialisations (organisation_id, lower(code));
CREATE TRIGGER trg_specialisations_updated_at
    BEFORE UPDATE ON specialisations
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE programme_offerings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    university_id UUID NOT NULL,
    department_id UUID NOT NULL,
    programme_id UUID NOT NULL,
    specialisation_id UUID,
    effective_from DATE,
    effective_to DATE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by UUID NOT NULL,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_programme_offerings_university
        FOREIGN KEY (university_id, organisation_id)
        REFERENCES universities (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT fk_programme_offerings_department
        FOREIGN KEY (department_id, organisation_id, university_id)
        REFERENCES academic_departments (id, organisation_id, university_id) ON DELETE RESTRICT,
    CONSTRAINT fk_programme_offerings_programme
        FOREIGN KEY (programme_id, organisation_id)
        REFERENCES programmes (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT fk_programme_offerings_specialisation
        FOREIGN KEY (specialisation_id, organisation_id)
        REFERENCES specialisations (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT uq_programme_offerings_id_org UNIQUE (id, organisation_id),
    CONSTRAINT chk_programme_offerings_dates CHECK (
        effective_to IS NULL OR effective_from IS NULL OR effective_to >= effective_from
    ),
    CONSTRAINT chk_programme_offerings_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_programme_offerings_version CHECK (version >= 0)
);

CREATE UNIQUE INDEX uq_programme_offerings_active_tuple
    ON programme_offerings (
        organisation_id,
        university_id,
        department_id,
        programme_id,
        COALESCE(specialisation_id, '00000000-0000-0000-0000-000000000000'::uuid)
    )
    WHERE status = 'ACTIVE';

CREATE INDEX idx_programme_offerings_lookup
    ON programme_offerings (organisation_id, university_id, department_id, programme_id, status);

CREATE TRIGGER trg_programme_offerings_updated_at
    BEFORE UPDATE ON programme_offerings
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE academic_master_audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    entity_type VARCHAR(50) NOT NULL,
    entity_id UUID NOT NULL,
    actor_id UUID NOT NULL,
    action VARCHAR(40) NOT NULL,
    old_values JSONB,
    new_values JSONB,
    correlation_id UUID,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_academic_audit_entity_type CHECK (btrim(entity_type) <> ''),
    CONSTRAINT chk_academic_audit_action CHECK (btrim(action) <> ''),
    CONSTRAINT chk_academic_audit_old_object CHECK (old_values IS NULL OR jsonb_typeof(old_values) = 'object'),
    CONSTRAINT chk_academic_audit_new_object CHECK (new_values IS NULL OR jsonb_typeof(new_values) = 'object')
);

CREATE INDEX idx_academic_master_audit_lookup
    ON academic_master_audit_logs (organisation_id, entity_type, entity_id, occurred_at DESC, id);

CREATE TRIGGER trg_academic_master_audit_append_only
    BEFORE UPDATE OR DELETE ON academic_master_audit_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();

COMMENT ON TABLE academic_departments IS 'University-scoped academic Department Master; optional external_department_id references Auth Service without cross-service FK.';
COMMENT ON TABLE programme_types IS 'Configurable Programme Type Master (e.g., REGULAR, PROFESSIONAL, INTEGRATED).';
COMMENT ON TABLE degrees IS 'Degree Master (e.g., BSC, MSC, MBA, BTECH).';
COMMENT ON TABLE programmes IS 'Programme Master linked to Degree and Programme Type.';
COMMENT ON TABLE specialisations IS 'Reusable Specialisation Master across programmes.';
COMMENT ON TABLE programme_offerings IS 'University + Department + Programme + optional Specialisation offering with duplicate prevention.';
COMMENT ON TABLE academic_master_audit_logs IS 'Append-only audit trail for academic master data changes.';
