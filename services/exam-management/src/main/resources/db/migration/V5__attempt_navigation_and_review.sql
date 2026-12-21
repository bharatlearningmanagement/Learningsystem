ALTER TABLE exam_attempts
    ADD COLUMN current_question_version_id UUID,
    ADD COLUMN marked_for_review JSONB NOT NULL DEFAULT '[]'::jsonb,
    ADD CONSTRAINT chk_exam_attempt_review_array CHECK (jsonb_typeof(marked_for_review) = 'array');
