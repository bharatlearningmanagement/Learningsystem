ALTER TABLE exam_attempts ADD COLUMN paper_snapshot_id UUID;

UPDATE exam_attempts attempt
SET paper_snapshot_id = exam.published_paper_snapshot_id
FROM examinations exam
WHERE exam.id = attempt.exam_id;

ALTER TABLE exam_attempts
    ALTER COLUMN paper_snapshot_id SET NOT NULL,
    ADD CONSTRAINT fk_exam_attempt_paper_snapshot
        FOREIGN KEY (paper_snapshot_id, exam_id)
        REFERENCES exam_paper_snapshots (id, exam_id) ON DELETE RESTRICT;
