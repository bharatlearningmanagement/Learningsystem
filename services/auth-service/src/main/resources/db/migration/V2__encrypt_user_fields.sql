-- DEV ONLY: removes existing test rows, because they are stored in plain text.
-- On a database with real data, you would write a migration that encrypts it instead.
TRUNCATE TABLE users;

ALTER TABLE users DROP CONSTRAINT users_email_key;
ALTER TABLE users ALTER COLUMN full_name TYPE TEXT;
ALTER TABLE users ALTER COLUMN email TYPE TEXT;
ALTER TABLE users ADD COLUMN email_hash VARCHAR(64) NOT NULL;
CREATE UNIQUE INDEX ux_users_email_hash ON users (email_hash);