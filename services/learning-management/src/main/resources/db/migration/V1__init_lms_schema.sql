-- =========================================================================
-- V1: Learning Management Service Schema (IIMT-CDOE Section B)
-- Zero duplicate academic/student/role masters. UUID refs only.
-- Zero cross-database foreign keys.
-- =========================================================================

CREATE SCHEMA IF NOT EXISTS learning_management;
SET search_path TO learning_management;

CREATE OR REPLACE FUNCTION learning_management.set_updated_at()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    NEW.updated_at = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$;

CREATE OR REPLACE FUNCTION learning_management.prevent_append_only_mutation()
RETURNS TRIGGER LANGUAGE plpgsql AS $$
BEGIN
    RAISE EXCEPTION 'Append-only table % cannot be modified or deleted', TG_TABLE_NAME;
END;
$$;

-- 1. LMS Student Access Gate State (NO duplicate enrolment master; tracks LMS activation/holds only)
CREATE TABLE IF NOT EXISTS lms_student_access (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    university_id UUID NOT NULL,
    student_id UUID NOT NULL,
    enrolment_id UUID NOT NULL,
    enrolment_code VARCHAR(80) NOT NULL,
    admission_ref VARCHAR(80),
    programme_structure_id UUID NOT NULL,
    semester_id UUID NOT NULL,
    access_status VARCHAR(30) NOT NULL CHECK (access_status IN ('ACTIVE', 'HOLD', 'SUSPENDED', 'EXPIRED', 'COMPLETED')),
    hold_reason VARCHAR(500),
    activated_by UUID,
    activated_at TIMESTAMPTZ,
    created_by UUID NOT NULL,
    updated_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_lms_access_tenant_student_enr UNIQUE (university_id, student_id, enrolment_id)
);
CREATE INDEX IF NOT EXISTS idx_lms_access_student ON lms_student_access (university_id, student_id, access_status);

-- 2. Self-Learning Material (SLM) with Approval Gate
CREATE TABLE IF NOT EXISTS slm_materials (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    university_id UUID NOT NULL,
    programme_structure_id UUID NOT NULL,
    semester_id UUID NOT NULL,
    subject_id UUID NOT NULL,
    slm_code VARCHAR(64) NOT NULL,
    title VARCHAR(240) NOT NULL,
    description TEXT,
    material_format VARCHAR(30) NOT NULL CHECK (material_format IN ('DIGITAL', 'PRINT', 'HYBRID')),
    edition_label VARCHAR(40) NOT NULL DEFAULT '1.0',
    object_key VARCHAR(600),
    file_name VARCHAR(255),
    file_size_bytes BIGINT,
    content_type VARCHAR(120),
    approval_status VARCHAR(32) NOT NULL CHECK (approval_status IN ('DRAFT', 'SUBMITTED', 'UNDER_REVIEW', 'APPROVED', 'REJECTED', 'RETURNED_FOR_CORRECTION')),
    review_remarks VARCHAR(1000),
    created_by UUID NOT NULL,
    submitted_by UUID,
    submitted_at TIMESTAMPTZ,
    reviewed_by UUID,
    approved_by UUID,
    approved_at TIMESTAMPTZ,
    updated_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_slm_tenant_code UNIQUE (university_id, slm_code)
);
CREATE INDEX IF NOT EXISTS idx_slm_lookup ON slm_materials (university_id, programme_structure_id, semester_id, subject_id, approval_status);

-- 3. SLM Dispatch Tracking
CREATE TABLE IF NOT EXISTS slm_dispatches (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    university_id UUID NOT NULL,
    slm_id UUID NOT NULL REFERENCES slm_materials(id),
    student_id UUID NOT NULL,
    enrolment_code VARCHAR(80) NOT NULL,
    dispatch_mode VARCHAR(24) NOT NULL CHECK (dispatch_mode IN ('DIGITAL', 'COURIER', 'POST', 'HANDOVER')),
    dispatch_status VARCHAR(24) NOT NULL CHECK (dispatch_status IN ('PENDING', 'DISPATCHED', 'DELIVERED', 'ACKNOWLEDGED', 'RETURNED')),
    tracking_reference VARCHAR(120),
    courier_name VARCHAR(120),
    dispatch_address VARCHAR(500),
    dispatched_at TIMESTAMPTZ,
    delivered_at TIMESTAMPTZ,
    acknowledged_at TIMESTAMPTZ,
    remarks VARCHAR(500),
    created_by UUID NOT NULL,
    updated_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_slm_dispatch_student UNIQUE (university_id, slm_id, student_id)
);
CREATE INDEX IF NOT EXISTS idx_slm_dispatch_student ON slm_dispatches (university_id, student_id, dispatch_status);

-- 4. Learning E-Content & Resources
CREATE TABLE IF NOT EXISTS lms_content (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    university_id UUID NOT NULL,
    programme_structure_id UUID NOT NULL,
    semester_id UUID NOT NULL,
    subject_id UUID NOT NULL,
    unit_number INTEGER NOT NULL CHECK (unit_number >= 1),
    unit_title VARCHAR(200) NOT NULL,
    title VARCHAR(240) NOT NULL,
    description TEXT,
    resource_type VARCHAR(30) NOT NULL CHECK (resource_type IN ('PDF', 'DOCUMENT', 'PRESENTATION', 'VIDEO_LINK', 'RECORDED_LECTURE', 'STUDY_NOTE', 'REFERENCE_LINK')),
    external_url VARCHAR(1000),
    object_key VARCHAR(600),
    file_name VARCHAR(255),
    file_size_bytes BIGINT,
    content_type VARCHAR(120),
    status VARCHAR(24) NOT NULL CHECK (status IN ('DRAFT', 'PUBLISHED', 'WITHDRAWN')),
    version_number INTEGER NOT NULL DEFAULT 1,
    published_at TIMESTAMPTZ,
    published_by UUID,
    withdrawn_at TIMESTAMPTZ,
    created_by UUID NOT NULL,
    updated_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_lms_content_lookup ON lms_content (university_id, programme_structure_id, semester_id, subject_id, status, unit_number);

-- 5. E-Content Version Snapshots
CREATE TABLE IF NOT EXISTS lms_content_versions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    university_id UUID NOT NULL,
    content_id UUID NOT NULL REFERENCES lms_content(id) ON DELETE CASCADE,
    version_number INTEGER NOT NULL,
    title VARCHAR(240) NOT NULL,
    description TEXT,
    external_url VARCHAR(1000),
    object_key VARCHAR(600),
    file_name VARCHAR(255),
    change_note VARCHAR(500),
    created_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_lms_content_version UNIQUE (content_id, version_number)
);

-- 6. Announcements
CREATE TABLE IF NOT EXISTS lms_announcements (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    university_id UUID NOT NULL,
    scope_type VARCHAR(24) NOT NULL CHECK (scope_type IN ('UNIVERSITY', 'PROGRAMME', 'SUBJECT')),
    programme_structure_id UUID,
    semester_id UUID,
    subject_id UUID,
    title VARCHAR(240) NOT NULL,
    body TEXT NOT NULL,
    priority VARCHAR(16) NOT NULL DEFAULT 'NORMAL' CHECK (priority IN ('NORMAL', 'IMPORTANT', 'URGENT')),
    pinned BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'ARCHIVED')),
    publish_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    expires_at TIMESTAMPTZ,
    created_by UUID NOT NULL,
    updated_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_lms_announcements_lookup ON lms_announcements (university_id, status, scope_type, publish_at DESC);

-- 7. Prescribed Learning Activities
CREATE TABLE IF NOT EXISTS lms_activities (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    university_id UUID NOT NULL,
    programme_structure_id UUID NOT NULL,
    semester_id UUID NOT NULL,
    subject_id UUID NOT NULL,
    title VARCHAR(240) NOT NULL,
    activity_type VARCHAR(30) NOT NULL CHECK (activity_type IN ('READING', 'CASE_STUDY', 'DISCUSSION_TASK', 'SELF_ASSESSMENT', 'PRACTICE_EXERCISE')),
    instructions TEXT NOT NULL,
    mandatory BOOLEAN NOT NULL DEFAULT TRUE,
    due_at TIMESTAMPTZ,
    status VARCHAR(20) NOT NULL DEFAULT 'PUBLISHED' CHECK (status IN ('DRAFT', 'PUBLISHED', 'ARCHIVED')),
    created_by UUID NOT NULL,
    updated_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_lms_activities_lookup ON lms_activities (university_id, programme_structure_id, semester_id, subject_id, status);

-- 8. Assignments & Internal Components (Strictly separate from formal CBT examinations)
CREATE TABLE IF NOT EXISTS lms_assignments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    university_id UUID NOT NULL,
    programme_structure_id UUID NOT NULL,
    semester_id UUID NOT NULL,
    subject_id UUID NOT NULL,
    title VARCHAR(240) NOT NULL,
    instructions TEXT NOT NULL,
    assignment_type VARCHAR(32) NOT NULL DEFAULT 'INTERNAL_ASSIGNMENT' CHECK (assignment_type IN ('INTERNAL_ASSIGNMENT', 'PROJECT_COMPONENT', 'TERM_PAPER', 'FORMATIVE_TASK')),
    max_marks NUMERIC(6,2) NOT NULL CHECK (max_marks > 0),
    weightage_pct NUMERIC(5,2) NOT NULL DEFAULT 0 CHECK (weightage_pct >= 0 AND weightage_pct <= 100),
    due_at TIMESTAMPTZ,
    allow_late_submission BOOLEAN NOT NULL DEFAULT FALSE,
    allow_resubmission BOOLEAN NOT NULL DEFAULT TRUE,
    max_attempts INTEGER NOT NULL DEFAULT 2 CHECK (max_attempts >= 1 AND max_attempts <= 5),
    attachment_object_key VARCHAR(600),
    attachment_file_name VARCHAR(255),
    status VARCHAR(24) NOT NULL CHECK (status IN ('DRAFT', 'PUBLISHED', 'CLOSED', 'ARCHIVED')),
    published_at TIMESTAMPTZ,
    published_by UUID,
    created_by UUID NOT NULL,
    updated_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_lms_assignments_lookup ON lms_assignments (university_id, programme_structure_id, semester_id, subject_id, status);

-- 9. Assignment Submissions & Internal Component Scores
CREATE TABLE IF NOT EXISTS lms_assignment_submissions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    university_id UUID NOT NULL,
    assignment_id UUID NOT NULL REFERENCES lms_assignments(id),
    student_id UUID NOT NULL,
    enrolment_code VARCHAR(80) NOT NULL,
    attempt_number INTEGER NOT NULL DEFAULT 1,
    submission_text TEXT,
    object_key VARCHAR(600),
    file_name VARCHAR(255),
    file_size_bytes BIGINT,
    content_type VARCHAR(120),
    late_submission BOOLEAN NOT NULL DEFAULT FALSE,
    status VARCHAR(24) NOT NULL CHECK (status IN ('SUBMITTED', 'UNDER_REVIEW', 'GRADED', 'RETURNED_FOR_RESUBMIT')),
    internal_score NUMERIC(6,2) CHECK (internal_score IS NULL OR internal_score >= 0),
    feedback TEXT,
    graded_by UUID,
    graded_at TIMESTAMPTZ,
    submitted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT uq_lms_submission_attempt UNIQUE (university_id, assignment_id, student_id, attempt_number)
);
CREATE INDEX IF NOT EXISTS idx_lms_submissions_student ON lms_assignment_submissions (university_id, student_id, assignment_id);
CREATE INDEX IF NOT EXISTS idx_lms_submissions_status ON lms_assignment_submissions (university_id, status);

-- 10. Student Learning Progress
CREATE TABLE IF NOT EXISTS lms_learning_progress (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    university_id UUID NOT NULL,
    student_id UUID NOT NULL,
    programme_structure_id UUID NOT NULL,
    semester_id UUID NOT NULL,
    subject_id UUID NOT NULL,
    item_type VARCHAR(24) NOT NULL CHECK (item_type IN ('SLM', 'CONTENT', 'ACTIVITY', 'ASSIGNMENT')),
    item_id UUID NOT NULL,
    reflection_note VARCHAR(1000),
    completed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_lms_progress_item UNIQUE (university_id, student_id, item_type, item_id)
);
CREATE INDEX IF NOT EXISTS idx_lms_progress_student ON lms_learning_progress (university_id, student_id, subject_id);

-- 11. Academic Support Requests
CREATE TABLE IF NOT EXISTS lms_support_requests (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    university_id UUID NOT NULL,
    student_id UUID NOT NULL,
    enrolment_code VARCHAR(80) NOT NULL,
    programme_structure_id UUID NOT NULL,
    semester_id UUID NOT NULL,
    subject_id UUID,
    category VARCHAR(32) NOT NULL CHECK (category IN ('ACADEMIC_QUERY', 'SLM_ISSUE', 'CONTENT_ACCESS', 'ASSIGNMENT_HELP', 'TECHNICAL')),
    subject_line VARCHAR(240) NOT NULL,
    description TEXT NOT NULL,
    priority VARCHAR(16) NOT NULL DEFAULT 'NORMAL' CHECK (priority IN ('NORMAL', 'HIGH', 'URGENT')),
    status VARCHAR(24) NOT NULL CHECK (status IN ('OPEN', 'IN_PROGRESS', 'RESOLVED', 'REOPENED', 'CLOSED')),
    assigned_to UUID,
    resolution_summary VARCHAR(1000),
    resolved_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_lms_support_lookup ON lms_support_requests (university_id, status, student_id);

-- 12. Academic Support Responses
CREATE TABLE IF NOT EXISTS lms_support_responses (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    university_id UUID NOT NULL,
    request_id UUID NOT NULL REFERENCES lms_support_requests(id) ON DELETE CASCADE,
    author_id UUID NOT NULL,
    author_role VARCHAR(40) NOT NULL,
    message TEXT NOT NULL,
    object_key VARCHAR(600),
    file_name VARCHAR(255),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_lms_support_resp ON lms_support_responses (request_id, created_at ASC);

-- 13. Append-Only Approval History
CREATE TABLE IF NOT EXISTS lms_approval_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    university_id UUID NOT NULL,
    entity_type VARCHAR(32) NOT NULL CHECK (entity_type IN ('SLM', 'ASSIGNMENT')),
    entity_id UUID NOT NULL,
    from_status VARCHAR(32),
    to_status VARCHAR(32) NOT NULL,
    action VARCHAR(40) NOT NULL,
    actor_id UUID NOT NULL,
    actor_role VARCHAR(40) NOT NULL,
    remarks VARCHAR(1000),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_lms_approval_entity ON lms_approval_history (university_id, entity_type, entity_id, occurred_at ASC);

-- 14. In-App Notification Log
CREATE TABLE IF NOT EXISTS lms_notifications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    university_id UUID NOT NULL,
    recipient_user_id UUID NOT NULL,
    event_type VARCHAR(60) NOT NULL,
    title VARCHAR(200) NOT NULL,
    message VARCHAR(1000) NOT NULL,
    reference_type VARCHAR(40),
    reference_id UUID,
    read_flag BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_lms_notifications_user ON lms_notifications (university_id, recipient_user_id, read_flag, created_at DESC);

-- 15. Append-Only Security & Workflow Audit Events
CREATE TABLE IF NOT EXISTS lms_audit_events (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    university_id UUID NOT NULL,
    correlation_id VARCHAR(100),
    actor_id UUID NOT NULL,
    actor_role VARCHAR(40) NOT NULL,
    action VARCHAR(80) NOT NULL,
    entity_type VARCHAR(50) NOT NULL,
    entity_id UUID,
    details VARCHAR(1000),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_lms_audit_lookup ON lms_audit_events (university_id, occurred_at DESC);

-- Append-only enforcement triggers
CREATE TRIGGER trg_lms_approval_history_immutable
    BEFORE UPDATE OR DELETE ON lms_approval_history
    FOR EACH ROW EXECUTE FUNCTION learning_management.prevent_append_only_mutation();

CREATE TRIGGER trg_lms_audit_events_immutable
    BEFORE UPDATE OR DELETE ON lms_audit_events
    FOR EACH ROW EXECUTE FUNCTION learning_management.prevent_append_only_mutation();
