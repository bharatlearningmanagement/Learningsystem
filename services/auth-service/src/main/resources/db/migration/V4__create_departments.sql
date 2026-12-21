CREATE TABLE departments (
    id UUID PRIMARY KEY,
    organisation_id UUID NOT NULL,
    name VARCHAR(150) NOT NULL,
    created_by UUID NOT NULL REFERENCES users(id),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_departments_name_not_blank CHECK (btrim(name) <> '')
);

CREATE UNIQUE INDEX uq_departments_organisation_name
    ON departments (organisation_id, lower(name));

CREATE TABLE department_members (
    department_id UUID NOT NULL REFERENCES departments(id) ON DELETE RESTRICT,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    PRIMARY KEY (department_id, user_id)
);

CREATE INDEX idx_department_members_user ON department_members(user_id, department_id);
