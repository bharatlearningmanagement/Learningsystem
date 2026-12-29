-- V38: GAP-001 — Add nullable Admission-to-Examination traceability references
-- Non-destructive migration: links academic student enrolments back to approved
-- Step 7 admission records without duplicating admission data or creating cross-DB FKs.

ALTER TABLE exam_management.student_enrolments
    ADD COLUMN IF NOT EXISTS admission_application_id UUID NULL,
    ADD COLUMN IF NOT EXISTS admission_ref VARCHAR(64) NULL;

CREATE INDEX IF NOT EXISTS idx_student_enrolments_admission_app
    ON exam_management.student_enrolments (university_id, admission_application_id)
    WHERE admission_application_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_student_enrolments_admission_ref
    ON exam_management.student_enrolments (university_id, admission_ref)
    WHERE admission_ref IS NOT NULL;
