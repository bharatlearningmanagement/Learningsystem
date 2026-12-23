-- Forward-only migration: Question Paper Blueprints, Course Question Type Config,
-- Descriptive Word Limits, Question Usage History, and Student Descriptive Answers.
-- Reuses existing universities, subjects, examinations, exam_attempts, and question_bank_versions.

-- 1. Add configurable answer_word_limit to existing question_bank_versions
ALTER TABLE question_bank_versions
    ADD COLUMN IF NOT EXISTS answer_word_limit INTEGER
        CHECK (answer_word_limit IS NULL OR answer_word_limit > 0);

-- 2. Course Question Type Configuration (no hardcoded word-to-mark mappings)
CREATE TABLE IF NOT EXISTS course_question_type_mappings (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    university_id UUID NOT NULL REFERENCES universities(id) ON DELETE RESTRICT,
    subject_id UUID NOT NULL REFERENCES subjects(id) ON DELETE RESTRICT,
    question_type VARCHAR(30) NOT NULL CHECK (question_type IN (
        'SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'MCQ', 'MULTIPLE_SELECT',
        'TRUE_FALSE', 'FILL_IN_THE_BLANKS', 'SHORT_ANSWER', 'LONG_ANSWER',
        'DESCRIPTIVE', 'NUMERICAL', 'MATCHING', 'CASE_STUDY', 'CODING', 'FILE_UPLOAD'
    )),
    default_marks NUMERIC(10, 2) NOT NULL CHECK (default_marks > 0),
    min_marks NUMERIC(10, 2) NOT NULL CHECK (min_marks > 0),
    max_marks NUMERIC(10, 2) NOT NULL CHECK (max_marks >= min_marks),
    allowed_marks_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    allowed_word_limits_json JSONB NOT NULL DEFAULT '[]'::jsonb,
    evaluation_method VARCHAR(30) NOT NULL DEFAULT 'MANUAL' CHECK (evaluation_method IN ('AUTO', 'MANUAL', 'HYBRID')),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    CONSTRAINT uq_cqtm_uni_subject_type UNIQUE (university_id, subject_id, question_type)
);

CREATE INDEX IF NOT EXISTS idx_cqtm_subject ON course_question_type_mappings (university_id, subject_id, active);

CREATE TRIGGER trg_cqtm_updated_at
    BEFORE UPDATE ON course_question_type_mappings
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- 3. Question Paper Blueprints (Central Authority for Examination Structure)
CREATE TABLE IF NOT EXISTS question_paper_blueprints (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    university_id UUID NOT NULL REFERENCES universities(id) ON DELETE RESTRICT,
    exam_id UUID REFERENCES examinations(id) ON DELETE RESTRICT,
    academic_session_id UUID REFERENCES academic_sessions(id) ON DELETE RESTRICT,
    programme_offering_id UUID REFERENCES programme_offerings(id) ON DELETE RESTRICT,
    semester_id UUID REFERENCES semesters(id) ON DELETE RESTRICT,
    subject_id UUID REFERENCES subjects(id) ON DELETE RESTRICT,
    blueprint_code VARCHAR(60) NOT NULL,
    title VARCHAR(200) NOT NULL CHECK (btrim(title) <> ''),
    blueprint_version INTEGER NOT NULL DEFAULT 1 CHECK (blueprint_version > 0),
    maximum_marks NUMERIC(10, 2) NOT NULL CHECK (maximum_marks > 0),
    duration_minutes INTEGER NOT NULL CHECK (duration_minutes > 0),
    status VARCHAR(25) NOT NULL DEFAULT 'DRAFT' CHECK (status IN ('DRAFT', 'APPROVED', 'ARCHIVED')),
    approved_by UUID,
    approved_at TIMESTAMPTZ,
    created_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    CONSTRAINT uq_qpb_uni_code_version UNIQUE (university_id, blueprint_code, blueprint_version)
);

CREATE INDEX IF NOT EXISTS idx_qpb_uni_exam_status ON question_paper_blueprints (university_id, exam_id, status);

CREATE TRIGGER trg_qpb_updated_at
    BEFORE UPDATE ON question_paper_blueprints
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

-- 4. Blueprint Sections (controls type, quantity, marks, word limit, mandatory/optional)
CREATE TABLE IF NOT EXISTS question_paper_blueprint_sections (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    blueprint_id UUID NOT NULL REFERENCES question_paper_blueprints(id) ON DELETE CASCADE,
    section_name VARCHAR(120) NOT NULL CHECK (btrim(section_name) <> ''),
    sequence_no INTEGER NOT NULL CHECK (sequence_no > 0),
    question_type VARCHAR(30) NOT NULL CHECK (question_type IN (
        'SINGLE_CHOICE', 'MULTIPLE_CHOICE', 'MCQ', 'MULTIPLE_SELECT',
        'TRUE_FALSE', 'FILL_IN_THE_BLANKS', 'SHORT_ANSWER', 'LONG_ANSWER',
        'DESCRIPTIVE', 'NUMERICAL', 'MATCHING', 'CASE_STUDY', 'CODING', 'FILE_UPLOAD'
    )),
    question_quantity INTEGER NOT NULL CHECK (question_quantity > 0),
    required_answer_count INTEGER NOT NULL CHECK (required_answer_count > 0 AND required_answer_count <= question_quantity),
    marks_per_question NUMERIC(10, 2) NOT NULL CHECK (marks_per_question > 0),
    descriptive_word_limit INTEGER CHECK (descriptive_word_limit IS NULL OR descriptive_word_limit > 0),
    mandatory BOOLEAN NOT NULL DEFAULT TRUE,
    difficulty_distribution_json JSONB NOT NULL DEFAULT '{}'::jsonb,
    section_total_marks NUMERIC(10, 2) NOT NULL CHECK (section_total_marks > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    CONSTRAINT uq_qpbs_blueprint_seq UNIQUE (blueprint_id, sequence_no)
);

CREATE INDEX IF NOT EXISTS idx_qpbs_blueprint ON question_paper_blueprint_sections (blueprint_id, sequence_no);

-- 5. Question Usage History (tracks reuse across blueprints, papers, and exams)
CREATE TABLE IF NOT EXISTS question_usage_history (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    university_id UUID REFERENCES universities(id) ON DELETE RESTRICT,
    question_id UUID NOT NULL REFERENCES question_bank_questions(id) ON DELETE RESTRICT,
    question_version_id UUID NOT NULL REFERENCES question_bank_versions(id) ON DELETE RESTRICT,
    blueprint_id UUID REFERENCES question_paper_blueprints(id) ON DELETE RESTRICT,
    paper_snapshot_id UUID REFERENCES exam_paper_snapshots(id) ON DELETE RESTRICT,
    exam_id UUID REFERENCES examinations(id) ON DELETE RESTRICT,
    used_by UUID NOT NULL,
    used_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp()
);

CREATE INDEX IF NOT EXISTS idx_quh_version ON question_usage_history (question_version_id, used_at DESC);
CREATE INDEX IF NOT EXISTS idx_quh_exam ON question_usage_history (exam_id);

-- 6. Student Descriptive Answers (rich text HTML + server-validated word count)
CREATE TABLE IF NOT EXISTS student_descriptive_answers (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    organisation_id UUID NOT NULL,
    university_id UUID REFERENCES universities(id) ON DELETE RESTRICT,
    attempt_id UUID NOT NULL REFERENCES exam_attempts(id) ON DELETE RESTRICT,
    question_version_id UUID NOT NULL REFERENCES question_bank_versions(id) ON DELETE RESTRICT,
    candidate_id UUID NOT NULL,
    answer_html TEXT NOT NULL DEFAULT '',
    word_count INTEGER NOT NULL DEFAULT 0 CHECK (word_count >= 0),
    max_word_limit INTEGER CHECK (max_word_limit IS NULL OR max_word_limit > 0),
    created_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT clock_timestamp(),
    version BIGINT NOT NULL DEFAULT 0 CHECK (version >= 0),
    CONSTRAINT uq_sda_attempt_question UNIQUE (attempt_id, question_version_id)
);

CREATE INDEX IF NOT EXISTS idx_sda_attempt ON student_descriptive_answers (attempt_id);

CREATE TRIGGER trg_sda_updated_at
    BEFORE UPDATE ON student_descriptive_answers
    FOR EACH ROW EXECUTE FUNCTION set_updated_at();

COMMENT ON TABLE course_question_type_mappings IS 'Configurable allowed question types, marks, and word limits per university course.';
COMMENT ON TABLE question_paper_blueprints IS 'Central authority for examination structure, max marks, duration, and versioning.';
COMMENT ON TABLE question_paper_blueprint_sections IS 'Section-level question type, quantity, marks, word limit, and optional/mandatory rules.';
COMMENT ON TABLE question_usage_history IS 'Tracks reuse of published question versions across blueprints, papers, and examinations.';
COMMENT ON TABLE student_descriptive_answers IS 'Stores sanitized rich text descriptive answers with server-validated word counts.';
