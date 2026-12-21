CREATE TABLE student_enrollments (
    id UUID PRIMARY KEY,
    organisation_id UUID NOT NULL,
    student_id UUID NOT NULL,
    enrollment_number VARCHAR(50) NOT NULL UNIQUE,
    institution_id UUID NOT NULL,
    course_id UUID NOT NULL,
    academic_year VARCHAR(9) NOT NULL CHECK (academic_year ~ '^[0-9]{4}-[0-9]{4}$'),
    semester INTEGER NOT NULL CHECK (semester BETWEEN 1 AND 30),
    status VARCHAR(20) NOT NULL CHECK (status IN
        ('DRAFT', 'SUBMITTED', 'UNDER_REVIEW', 'APPROVED', 'REJECTED', 'SUSPENDED', 'REVOKED')),
    submitted_at TIMESTAMPTZ,
    approved_at TIMESTAMPTZ,
    approved_by UUID,
    rejection_reason VARCHAR(2000),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    UNIQUE (id, organisation_id, student_id),
    FOREIGN KEY (course_id, organisation_id, institution_id)
        REFERENCES enrollment_courses (id, organisation_id, institution_id),
    CHECK ((approved_at IS NULL) = (approved_by IS NULL))
);

CREATE UNIQUE INDEX uq_student_enrollments_active
    ON student_enrollments (organisation_id, student_id, institution_id, course_id, academic_year, semester)
    WHERE status IN ('DRAFT', 'SUBMITTED', 'UNDER_REVIEW', 'APPROVED', 'SUSPENDED');
CREATE INDEX idx_student_enrollments_owner
    ON student_enrollments (organisation_id, student_id, created_at DESC, id);
CREATE INDEX idx_student_enrollments_review
    ON student_enrollments (organisation_id, status, submitted_at, id);

CREATE TABLE enrollment_audit_logs (
    id UUID PRIMARY KEY,
    enrollment_id UUID NOT NULL,
    organisation_id UUID NOT NULL,
    student_id UUID NOT NULL,
    actor_id UUID NOT NULL,
    action VARCHAR(40) NOT NULL,
    previous_status VARCHAR(20),
    new_status VARCHAR(20) NOT NULL,
    remarks VARCHAR(2000),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    FOREIGN KEY (enrollment_id, organisation_id, student_id)
        REFERENCES student_enrollments (id, organisation_id, student_id)
);

CREATE INDEX idx_enrollment_audit_history
    ON enrollment_audit_logs (enrollment_id, occurred_at, id);
