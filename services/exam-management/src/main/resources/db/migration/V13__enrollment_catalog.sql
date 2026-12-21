CREATE TABLE enrollment_institutions (
    id UUID PRIMARY KEY,
    organisation_id UUID NOT NULL,
    name VARCHAR(150) NOT NULL CHECK (length(trim(name)) BETWEEN 1 AND 150),
    created_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (id, organisation_id)
);

CREATE UNIQUE INDEX uq_enrollment_institution_name
    ON enrollment_institutions (organisation_id, lower(name));

CREATE TABLE enrollment_courses (
    id UUID PRIMARY KEY,
    organisation_id UUID NOT NULL,
    institution_id UUID NOT NULL,
    name VARCHAR(150) NOT NULL CHECK (length(trim(name)) BETWEEN 1 AND 150),
    created_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (id, organisation_id, institution_id),
    FOREIGN KEY (institution_id, organisation_id)
        REFERENCES enrollment_institutions (id, organisation_id)
);

CREATE UNIQUE INDEX uq_enrollment_course_name
    ON enrollment_courses (organisation_id, institution_id, lower(name));
