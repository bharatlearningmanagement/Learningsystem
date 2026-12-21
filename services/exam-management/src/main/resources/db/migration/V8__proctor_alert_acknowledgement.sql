ALTER TABLE exam_proctor_events
    ADD COLUMN acknowledged_at TIMESTAMPTZ,
    ADD COLUMN acknowledged_by UUID,
    ADD CONSTRAINT chk_proctor_alert_acknowledgement
        CHECK ((acknowledged_at IS NULL) = (acknowledged_by IS NULL));

CREATE INDEX idx_exam_proctor_events_unacknowledged
    ON exam_proctor_events (received_at, id) WHERE acknowledged_at IS NULL;
