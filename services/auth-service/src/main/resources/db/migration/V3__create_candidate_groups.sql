CREATE TABLE IF NOT EXISTS candidate_groups (
    id UUID PRIMARY KEY,
    organisation_id UUID NOT NULL,
    group_name VARCHAR(150) NOT NULL,
    created_by UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_candidate_groups_name_not_blank CHECK (btrim(group_name) <> '')
);

CREATE UNIQUE INDEX IF NOT EXISTS uq_candidate_groups_organisation_name
    ON candidate_groups (organisation_id, lower(group_name));

CREATE TABLE IF NOT EXISTS candidate_group_members (
    group_id UUID NOT NULL REFERENCES candidate_groups(id) ON DELETE CASCADE,
    user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    PRIMARY KEY (group_id, user_id)
);

CREATE INDEX IF NOT EXISTS idx_candidate_group_members_user
    ON candidate_group_members (user_id);
