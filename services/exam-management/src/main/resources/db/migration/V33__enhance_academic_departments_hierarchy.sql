-- ============================================================================
-- V33: Enhance academic_departments with hierarchy, short_name, department_type,
-- SUSPENDED status, and recommended SaaS metadata fields.
-- Non-breaking: preserves all existing rows, IDs, and wider code/name lengths.
-- ============================================================================

SET search_path TO exam_management;

ALTER TABLE academic_departments
    ADD COLUMN IF NOT EXISTS short_name VARCHAR(50),
    ADD COLUMN IF NOT EXISTS department_type VARCHAR(30) NOT NULL DEFAULT 'ACADEMIC',
    ADD COLUMN IF NOT EXISTS parent_department_id UUID,
    ADD COLUMN IF NOT EXISTS head_of_department_user_id UUID,
    ADD COLUMN IF NOT EXISTS contact_email VARCHAR(150),
    ADD COLUMN IF NOT EXISTS contact_phone VARCHAR(30),
    ADD COLUMN IF NOT EXISTS building_location VARCHAR(150),
    ADD COLUMN IF NOT EXISTS established_year INTEGER,
    ADD COLUMN IF NOT EXISTS display_order INTEGER NOT NULL DEFAULT 0;

-- Allow SUSPENDED status in addition to ACTIVE and INACTIVE
ALTER TABLE academic_departments
    DROP CONSTRAINT IF EXISTS chk_academic_departments_status;

ALTER TABLE academic_departments
    ADD CONSTRAINT chk_academic_departments_status
        CHECK (status IN ('ACTIVE', 'INACTIVE', 'SUSPENDED'));

-- Enforce Department Type enum values
ALTER TABLE academic_departments
    DROP CONSTRAINT IF EXISTS chk_academic_departments_type;

ALTER TABLE academic_departments
    ADD CONSTRAINT chk_academic_departments_type
        CHECK (department_type IN ('ACADEMIC', 'ADMINISTRATIVE', 'RESEARCH'));

-- Prevent a department from being its own parent
ALTER TABLE academic_departments
    DROP CONSTRAINT IF EXISTS chk_academic_departments_not_self_parent;

ALTER TABLE academic_departments
    ADD CONSTRAINT chk_academic_departments_not_self_parent
        CHECK (parent_department_id IS NULL OR parent_department_id <> id);

-- Tenant-safe self-referencing FK for hierarchical departments
ALTER TABLE academic_departments
    DROP CONSTRAINT IF EXISTS fk_academic_departments_parent;

ALTER TABLE academic_departments
    ADD CONSTRAINT fk_academic_departments_parent
        FOREIGN KEY (parent_department_id, organisation_id, university_id)
        REFERENCES academic_departments (id, organisation_id, university_id)
        ON DELETE RESTRICT;

-- Backfill short_name from code where empty
UPDATE academic_departments
SET short_name = code
WHERE short_name IS NULL;

-- Helpful indexes for hierarchy & filtering
CREATE INDEX IF NOT EXISTS idx_academic_departments_parent
    ON academic_departments (parent_department_id)
    WHERE parent_department_id IS NOT NULL;

CREATE INDEX IF NOT EXISTS idx_academic_departments_uni_type_status
    ON academic_departments (university_id, department_type, status);
