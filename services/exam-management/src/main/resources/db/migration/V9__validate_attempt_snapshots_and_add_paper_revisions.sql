DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM exam_attempts attempt
        JOIN examinations exam ON exam.id = attempt.exam_id
        WHERE (SELECT COUNT(*) FROM exam_paper_snapshots snapshot
               WHERE snapshot.exam_id = exam.id AND snapshot.status IN ('PUBLISHED', 'RETIRED')) <> 1
           OR NOT EXISTS (
               SELECT 1 FROM exam_paper_snapshots snapshot
               WHERE snapshot.id = attempt.paper_snapshot_id
                 AND snapshot.id = exam.published_paper_snapshot_id
                 AND snapshot.exam_id = exam.id AND snapshot.status = 'PUBLISHED'
           )
           OR EXISTS (
               SELECT 1 FROM jsonb_object_keys(attempt.answers) AS answer(question_id)
               WHERE NOT EXISTS (
                   SELECT 1 FROM exam_paper_items item
                   WHERE item.snapshot_id = attempt.paper_snapshot_id
                     AND item.question_version_id::text = answer.question_id
               )
           )
    ) THEN
        RAISE EXCEPTION 'Cannot safely determine paper snapshots for existing attempts; reconcile paper history before migration';
    END IF;
END;
$$;

CREATE FUNCTION prevent_attempt_snapshot_change()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF OLD.paper_snapshot_id IS DISTINCT FROM NEW.paper_snapshot_id THEN
        RAISE EXCEPTION 'An attempt paper snapshot cannot be changed'
            USING ERRCODE = 'check_violation';
    END IF;
    RETURN NEW;
END;
$$;

CREATE TRIGGER trg_exam_attempt_snapshot_immutable
    BEFORE UPDATE OF paper_snapshot_id ON exam_attempts
    FOR EACH ROW EXECUTE FUNCTION prevent_attempt_snapshot_change();

CREATE TABLE exam_paper_revisions (
    snapshot_id UUID PRIMARY KEY,
    exam_id UUID NOT NULL,
    source_snapshot_id UUID NOT NULL,
    CONSTRAINT fk_revision_snapshot FOREIGN KEY (snapshot_id, exam_id)
        REFERENCES exam_paper_snapshots (id, exam_id) ON DELETE RESTRICT,
    CONSTRAINT fk_revision_source FOREIGN KEY (source_snapshot_id, exam_id)
        REFERENCES exam_paper_snapshots (id, exam_id) ON DELETE RESTRICT,
    CONSTRAINT chk_revision_distinct_snapshots CHECK (snapshot_id <> source_snapshot_id)
);
