ALTER TABLE examinations
    ADD COLUMN deleted_at TIMESTAMPTZ,
    ADD CONSTRAINT chk_examinations_deleted_draft
        CHECK (deleted_at IS NULL OR status = 'DRAFT');

ALTER TABLE examinations DROP CONSTRAINT uq_examinations_organisation_code;
CREATE UNIQUE INDEX uq_examinations_active_organisation_code
    ON examinations (organisation_id, exam_code) WHERE deleted_at IS NULL;

COMMENT ON COLUMN examinations.deleted_at IS
    'Soft deletion for draft examinations; related configuration and append-only history are retained.';
