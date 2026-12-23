CREATE TABLE universities (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    code VARCHAR(50) NOT NULL,
    name VARCHAR(200) NOT NULL,
    short_name VARCHAR(60),
    legal_name VARCHAR(250),
    university_type VARCHAR(40) NOT NULL DEFAULT 'PUBLIC',
    established_year INTEGER,
    accreditation_body VARCHAR(120),
    accreditation_grade VARCHAR(40),
    registration_number VARCHAR(100),
    website_url VARCHAR(500),
    email VARCHAR(200),
    phone VARCHAR(50),
    address_line1 VARCHAR(255),
    address_line2 VARCHAR(255),
    city VARCHAR(100),
    state VARCHAR(100),
    postal_code VARCHAR(30),
    country VARCHAR(100),
    timezone VARCHAR(80) NOT NULL DEFAULT 'UTC',
    is_default BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    created_by UUID NOT NULL,
    updated_by UUID,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_universities_id_organisation UNIQUE (id, organisation_id),
    CONSTRAINT chk_universities_code_not_blank CHECK (btrim(code) <> ''),
    CONSTRAINT chk_universities_name_not_blank CHECK (btrim(name) <> ''),
    CONSTRAINT chk_universities_timezone_not_blank CHECK (btrim(timezone) <> ''),
    CONSTRAINT chk_universities_type CHECK (
        university_type IN ('PUBLIC', 'PRIVATE', 'DEEMED', 'CENTRAL', 'STATE', 'AUTONOMOUS', 'OPEN', 'OTHER')
    ),
    CONSTRAINT chk_universities_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT chk_universities_established_year CHECK (
        established_year IS NULL OR established_year BETWEEN 1000 AND 2200
    ),
    CONSTRAINT chk_universities_default_active CHECK (NOT is_default OR status = 'ACTIVE'),
    CONSTRAINT chk_universities_version CHECK (version >= 0)
);

CREATE UNIQUE INDEX uq_universities_org_code
    ON universities (organisation_id, lower(code));

CREATE UNIQUE INDEX uq_universities_org_default
    ON universities (organisation_id)
    WHERE is_default = TRUE;

CREATE INDEX idx_universities_org_status_name
    ON universities (organisation_id, status, lower(name), id);

CREATE TRIGGER trg_universities_updated_at
    BEFORE UPDATE ON universities
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE university_branding (
    university_id UUID PRIMARY KEY,
    organisation_id UUID NOT NULL,
    display_title VARCHAR(200),
    tagline VARCHAR(250),
    logo_url VARCHAR(500),
    emblem_url VARCHAR(500),
    favicon_url VARCHAR(500),
    primary_color VARCHAR(7) NOT NULL DEFAULT '#1E3A5F',
    secondary_color VARCHAR(7) NOT NULL DEFAULT '#0F766E',
    accent_color VARCHAR(7) NOT NULL DEFAULT '#D97706',
    document_header_text VARCHAR(500),
    document_footer_text VARCHAR(500),
    admit_card_footer_note VARCHAR(1000),
    marksheet_footer_note VARCHAR(1000),
    signatory_name VARCHAR(150),
    signatory_designation VARCHAR(150),
    support_email VARCHAR(200),
    support_phone VARCHAR(50),
    updated_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_university_branding_university
        FOREIGN KEY (university_id, organisation_id)
        REFERENCES universities (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT chk_university_branding_primary_color CHECK (primary_color ~ '^#[0-9A-Fa-f]{6}$'),
    CONSTRAINT chk_university_branding_secondary_color CHECK (secondary_color ~ '^#[0-9A-Fa-f]{6}$'),
    CONSTRAINT chk_university_branding_accent_color CHECK (accent_color ~ '^#[0-9A-Fa-f]{6}$'),
    CONSTRAINT chk_university_branding_version CHECK (version >= 0)
);

CREATE TRIGGER trg_university_branding_updated_at
    BEFORE UPDATE ON university_branding
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

CREATE TABLE university_audit_logs (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    university_id UUID NOT NULL,
    actor_id UUID NOT NULL,
    action VARCHAR(40) NOT NULL,
    old_values JSONB,
    new_values JSONB,
    correlation_id UUID,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_university_audit_logs_university
        FOREIGN KEY (university_id, organisation_id)
        REFERENCES universities (id, organisation_id) ON DELETE RESTRICT,
    CONSTRAINT chk_university_audit_action CHECK (
        action IN ('CREATED', 'UPDATED', 'ACTIVATED', 'DEACTIVATED', 'SET_DEFAULT', 'BRANDING_UPDATED')
    ),
    CONSTRAINT chk_university_audit_old_values_object CHECK (
        old_values IS NULL OR jsonb_typeof(old_values) = 'object'
    ),
    CONSTRAINT chk_university_audit_new_values_object CHECK (
        new_values IS NULL OR jsonb_typeof(new_values) = 'object'
    )
);

CREATE INDEX idx_university_audit_logs_history
    ON university_audit_logs (organisation_id, university_id, occurred_at DESC, id);

CREATE TRIGGER trg_university_audit_logs_append_only
    BEFORE UPDATE OR DELETE ON university_audit_logs
    FOR EACH ROW EXECUTE FUNCTION prevent_history_mutation();

COMMENT ON TABLE universities IS 'Canonical University Master records scoped per organisation.';
COMMENT ON TABLE university_branding IS 'University visual branding and document header/footer configuration (1:1 with universities).';
COMMENT ON TABLE university_audit_logs IS 'Append-only audit trail for University Master and Branding mutations.';
