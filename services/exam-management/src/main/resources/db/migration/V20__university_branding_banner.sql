ALTER TABLE university_branding
    ADD COLUMN banner_url VARCHAR(500);

COMMENT ON COLUMN university_branding.banner_url IS 'Optional banner image URL displayed beneath the university branding header.';
