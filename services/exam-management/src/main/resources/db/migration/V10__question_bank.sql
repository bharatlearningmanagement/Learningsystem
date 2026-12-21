CREATE TABLE question_bank_questions (
    id UUID PRIMARY KEY,
    organisation_id UUID NOT NULL,
    created_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_question_bank_questions_organisation
    ON question_bank_questions (organisation_id, created_at DESC);

CREATE TABLE question_bank_versions (
    id UUID PRIMARY KEY,
    question_id UUID NOT NULL REFERENCES question_bank_questions(id) ON DELETE RESTRICT,
    version_number INTEGER NOT NULL CHECK (version_number > 0),
    subject_id UUID NOT NULL,
    difficulty VARCHAR(10) NOT NULL CHECK (difficulty IN ('EASY', 'MEDIUM', 'HARD')),
    question_type VARCHAR(20) NOT NULL CHECK (question_type IN ('SINGLE_CHOICE', 'MULTIPLE_CHOICE')),
    question_text TEXT NOT NULL CHECK (length(btrim(question_text)) > 0),
    status VARCHAR(10) NOT NULL CHECK (status IN ('DRAFT', 'PUBLISHED')),
    created_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    published_by UUID,
    published_at TIMESTAMPTZ,
    CONSTRAINT uq_question_bank_version UNIQUE (question_id, version_number),
    CONSTRAINT chk_question_bank_publication CHECK (
        (status = 'DRAFT' AND published_by IS NULL AND published_at IS NULL)
        OR (status = 'PUBLISHED' AND published_by IS NOT NULL AND published_at IS NOT NULL))
);

CREATE INDEX idx_question_bank_versions_search
    ON question_bank_versions (status, subject_id, difficulty, question_type);

CREATE TABLE question_bank_options (
    id UUID PRIMARY KEY,
    version_id UUID NOT NULL REFERENCES question_bank_versions(id) ON DELETE RESTRICT,
    option_order INTEGER NOT NULL CHECK (option_order > 0),
    option_text TEXT NOT NULL CHECK (length(btrim(option_text)) > 0),
    is_correct BOOLEAN NOT NULL,
    CONSTRAINT uq_question_bank_option_order UNIQUE (version_id, option_order)
);

CREATE FUNCTION prevent_published_question_changes() RETURNS TRIGGER
LANGUAGE plpgsql AS $$
DECLARE parent_status VARCHAR(10);
BEGIN
    IF TG_TABLE_NAME = 'question_bank_versions' THEN
        IF OLD.status = 'PUBLISHED' THEN
            RAISE EXCEPTION 'Published question versions are immutable' USING ERRCODE = 'check_violation';
        END IF;
        IF TG_OP = 'UPDATE' AND NEW.status = 'PUBLISHED' AND
            ROW(OLD.id, OLD.question_id, OLD.version_number, OLD.subject_id, OLD.difficulty,
                OLD.question_type, OLD.question_text, OLD.created_by, OLD.created_at)
            IS DISTINCT FROM
            ROW(NEW.id, NEW.question_id, NEW.version_number, NEW.subject_id, NEW.difficulty,
                NEW.question_type, NEW.question_text, NEW.created_by, NEW.created_at) THEN
            RAISE EXCEPTION 'Question content cannot change during publication' USING ERRCODE = 'check_violation';
        END IF;
    ELSE
        IF TG_OP = 'UPDATE' AND NEW.version_id IS DISTINCT FROM OLD.version_id THEN
            RAISE EXCEPTION 'Options cannot be moved between versions' USING ERRCODE = 'check_violation';
        END IF;
        SELECT status INTO parent_status FROM question_bank_versions
            WHERE id = CASE WHEN TG_OP = 'INSERT' THEN NEW.version_id ELSE OLD.version_id END
            FOR UPDATE;
        IF parent_status IS DISTINCT FROM 'DRAFT' THEN
            RAISE EXCEPTION 'Only draft question options can be modified' USING ERRCODE = 'check_violation';
        END IF;
    END IF;
    IF TG_OP = 'DELETE' THEN RETURN OLD; END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_question_bank_versions_immutable
    BEFORE UPDATE OR DELETE ON question_bank_versions
    FOR EACH ROW EXECUTE FUNCTION prevent_published_question_changes();
CREATE TRIGGER trg_question_bank_options_immutable
    BEFORE INSERT OR UPDATE OR DELETE ON question_bank_options
    FOR EACH ROW EXECUTE FUNCTION prevent_published_question_changes();
