-- Expand existing question_bank_versions to support descriptive and multi-format university questions
ALTER TABLE question_bank_versions
    DROP CONSTRAINT IF EXISTS question_bank_versions_question_type_check;

ALTER TABLE question_bank_versions
    ADD CONSTRAINT chk_question_bank_versions_type CHECK (
        question_type IN (
            'SINGLE_CHOICE', 'MULTIPLE_CHOICE',
            'MCQ', 'MULTIPLE_SELECT', 'TRUE_FALSE',
            'SHORT_ANSWER', 'LONG_ANSWER', 'DESCRIPTIVE',
            'NUMERICAL', 'FILE_UPLOAD'
        )
    ),
    ADD COLUMN question_code VARCHAR(60),
    ADD COLUMN programme_subject_mapping_id UUID,
    ADD COLUMN description TEXT,
    ADD COLUMN maximum_marks NUMERIC(10, 2),
    ADD COLUMN expected_answer TEXT,
    ADD COLUMN evaluation_guidelines TEXT;

ALTER TABLE question_bank_versions
    ADD CONSTRAINT chk_qbv_max_marks_positive CHECK (maximum_marks IS NULL OR maximum_marks > 0);

CREATE INDEX idx_qbv_psm_status
    ON question_bank_versions (programme_subject_mapping_id, status)
    WHERE programme_subject_mapping_id IS NOT NULL;

CREATE TABLE question_attachments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    question_version_id UUID NOT NULL REFERENCES question_bank_versions (id) ON DELETE RESTRICT,
    storage_key VARCHAR(255) NOT NULL UNIQUE,
    original_filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    file_extension VARCHAR(10) NOT NULL,
    size_bytes BIGINT NOT NULL CHECK (size_bytes > 0),
    sha256_hash VARCHAR(64) NOT NULL CHECK (sha256_hash ~ '^[0-9a-f]{64}$'),
    scan_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (scan_status IN ('PENDING', 'CLEAN', 'REJECTED')),
    uploaded_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_qa_extension CHECK (lower(file_extension) IN ('pdf', 'docx', 'jpg', 'jpeg', 'png'))
);

CREATE INDEX idx_question_attachments_version
    ON question_attachments (organisation_id, question_version_id, created_at);

CREATE TABLE student_answer_attachments (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    attempt_id UUID NOT NULL REFERENCES exam_attempts (id) ON DELETE RESTRICT,
    question_version_id UUID NOT NULL,
    candidate_id UUID NOT NULL,
    storage_key VARCHAR(255) NOT NULL UNIQUE,
    original_filename VARCHAR(255) NOT NULL,
    content_type VARCHAR(100) NOT NULL,
    file_extension VARCHAR(10) NOT NULL,
    size_bytes BIGINT NOT NULL CHECK (size_bytes > 0),
    sha256_hash VARCHAR(64) NOT NULL CHECK (sha256_hash ~ '^[0-9a-f]{64}$'),
    scan_status VARCHAR(20) NOT NULL DEFAULT 'PENDING' CHECK (scan_status IN ('PENDING', 'CLEAN', 'REJECTED')),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_saa_extension CHECK (lower(file_extension) IN ('pdf', 'docx', 'jpg', 'jpeg', 'png'))
);

CREATE INDEX idx_student_answer_attachments_attempt
    ON student_answer_attachments (organisation_id, attempt_id, question_version_id);

COMMENT ON TABLE question_attachments IS 'Validated attachment metadata for Question Bank versions (PDF/DOCX/JPG/JPEG/PNG).';
COMMENT ON TABLE student_answer_attachments IS 'Validated attachment metadata for student descriptive answer uploads.';
