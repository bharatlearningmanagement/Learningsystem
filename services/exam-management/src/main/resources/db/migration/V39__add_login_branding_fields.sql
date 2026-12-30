-- V39: Tenant-aware pre-login branding fields (non-destructive)
-- Keeps one reusable login page for all universities; new universities are onboarded by config only.

ALTER TABLE exam_management.universities
    ADD COLUMN IF NOT EXISTS custom_domain VARCHAR(255) NULL;

CREATE UNIQUE INDEX IF NOT EXISTS uq_universities_custom_domain
    ON exam_management.universities (LOWER(custom_domain))
    WHERE custom_domain IS NOT NULL;

ALTER TABLE exam_management.university_branding
    ADD COLUMN IF NOT EXISTS login_heading VARCHAR(160) NULL,
    ADD COLUMN IF NOT EXISTS login_subheading VARCHAR(300) NULL,
    ADD COLUMN IF NOT EXISTS policy_links_json JSONB NULL,
    ADD COLUMN IF NOT EXISTS vendor_name VARCHAR(120) NULL,
    ADD COLUMN IF NOT EXISTS vendor_logo_url VARCHAR(500) NULL;
