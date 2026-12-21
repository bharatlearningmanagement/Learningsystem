CREATE TABLE exam_examiner_delegations (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    exam_id UUID NOT NULL REFERENCES examinations(id) ON DELETE CASCADE,
    examiner_id UUID NOT NULL,
    granted_by UUID NOT NULL,
    granted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_exam_examiner_delegations UNIQUE (exam_id, examiner_id)
);

CREATE INDEX idx_exam_examiner_delegations_examiner
    ON exam_examiner_delegations (examiner_id, exam_id);
