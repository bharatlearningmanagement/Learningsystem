-- ============================================================================
-- MULTI-UNIVERSITY USER & ROLE MAPPING TEMPLATE (IDEMPOTENT)
-- Schema: exam_management
-- Purpose: Map global user UUIDs (from auth_db.users) to Apex State University
--          (ASU) and Horizon Global University (HGU) with explicit scoped roles.
--
-- Supports:
--   * Multiple users per role (Department Admin, Exam Controller, Examiner, Proctor, Student)
--   * One user belonging to multiple universities with DIFFERENT roles
--   * Department-scoped DEPARTMENT_ADMIN assignments (scope_ref_id = department_id)
--   * Audit history in user_university_assignment_history & user_university_role_history
--
-- Replace the placeholder UUIDs below with actual UUIDs from auth_db.users:
--   SELECT id, role FROM users ORDER BY role, id;
-- ============================================================================

SET search_path TO exam_management;

-- Deterministic seed references from master-data-seed.sql:
--   Organisation ID : 30000000-0000-4000-8000-000000000002
--   Actor ID        : 30000000-0000-4000-8000-000000000001
--   ASU (University): 41000000-0000-4000-8000-000000000001
--   HGU (University): 41000000-0000-4000-8000-000000000002
--   ASU CSE Dept    : 42000000-0000-4000-8000-000000000001
--   ASU ECE Dept    : 42000000-0000-4000-8000-000000000002
--   HGU IT Dept     : 42000000-0000-4000-8000-000000000005

-- 1. Define desired mappings in a temp table (edit user_id values to match auth_db.users)
WITH mapping_input (user_id, university_id, role_code, scope_type, scope_ref_id, is_default, reason) AS (
    VALUES
        -- Multi-University Admin mapped to BOTH ASU and HGU
        ('60000000-0000-4000-8000-000000000001'::uuid, '41000000-0000-4000-8000-000000000001'::uuid, 'MULTI_UNIVERSITY_ADMIN', 'MULTI_UNIVERSITY', NULL::uuid, TRUE,  'Oversees ASU operations'),
        ('60000000-0000-4000-8000-000000000001'::uuid, '41000000-0000-4000-8000-000000000002'::uuid, 'MULTI_UNIVERSITY_ADMIN', 'MULTI_UNIVERSITY', NULL::uuid, FALSE, 'Oversees HGU operations'),

        -- University Admins (independent per university)
        ('60000000-0000-4000-8000-000000000002'::uuid, '41000000-0000-4000-8000-000000000001'::uuid, 'UNIVERSITY_ADMIN', 'UNIVERSITY', '41000000-0000-4000-8000-000000000001'::uuid, TRUE, 'ASU Primary Admin'),
        ('60000000-0000-4000-8000-000000000003'::uuid, '41000000-0000-4000-8000-000000000002'::uuid, 'UNIVERSITY_ADMIN', 'UNIVERSITY', '41000000-0000-4000-8000-000000000002'::uuid, TRUE, 'HGU Primary Admin'),

        -- Department Admins (explicitly scoped to their department)
        ('60000000-0000-4000-8000-000000000004'::uuid, '41000000-0000-4000-8000-000000000001'::uuid, 'DEPARTMENT_ADMIN', 'DEPARTMENT', '42000000-0000-4000-8000-000000000001'::uuid, TRUE, 'ASU CSE Department Head'),
        ('60000000-0000-4000-8000-000000000005'::uuid, '41000000-0000-4000-8000-000000000001'::uuid, 'DEPARTMENT_ADMIN', 'DEPARTMENT', '42000000-0000-4000-8000-000000000002'::uuid, TRUE, 'ASU ECE Department Head'),
        ('60000000-0000-4000-8000-000000000006'::uuid, '41000000-0000-4000-8000-000000000002'::uuid, 'DEPARTMENT_ADMIN', 'DEPARTMENT', '42000000-0000-4000-8000-000000000005'::uuid, TRUE, 'HGU IT Department Head'),

        -- Exam Controllers (multiple per university)
        ('60000000-0000-4000-8000-000000000007'::uuid, '41000000-0000-4000-8000-000000000001'::uuid, 'EXAM_CONTROLLER', 'UNIVERSITY', '41000000-0000-4000-8000-000000000001'::uuid, TRUE, 'ASU Chief Exam Controller'),
        ('60000000-0000-4000-8000-000000000008'::uuid, '41000000-0000-4000-8000-000000000001'::uuid, 'EXAM_CONTROLLER', 'UNIVERSITY', '41000000-0000-4000-8000-000000000001'::uuid, TRUE, 'ASU Assistant Exam Controller'),
        ('60000000-0000-4000-8000-000000000009'::uuid, '41000000-0000-4000-8000-000000000002'::uuid, 'EXAM_CONTROLLER', 'UNIVERSITY', '41000000-0000-4000-8000-000000000002'::uuid, TRUE, 'HGU Exam Controller'),

        -- Examiners (including cross-university role switching example!)
        ('60000000-0000-4000-8000-000000000010'::uuid, '41000000-0000-4000-8000-000000000001'::uuid, 'EXAMINER', 'EXAMINATION', NULL::uuid, TRUE,  'ASU Examiner'),
        ('60000000-0000-4000-8000-000000000010'::uuid, '41000000-0000-4000-8000-000000000002'::uuid, 'PROCTOR',  'EXAMINATION', NULL::uuid, FALSE, 'Cross-tenant: Proctor at HGU'),
        ('60000000-0000-4000-8000-000000000011'::uuid, '41000000-0000-4000-8000-000000000001'::uuid, 'EXAMINER', 'EXAMINATION', NULL::uuid, TRUE,  'ASU Secondary Examiner'),
        ('60000000-0000-4000-8000-000000000012'::uuid, '41000000-0000-4000-8000-000000000002'::uuid, 'EXAMINER', 'EXAMINATION', NULL::uuid, TRUE,  'HGU Examiner'),

        -- Proctors
        ('60000000-0000-4000-8000-000000000013'::uuid, '41000000-0000-4000-8000-000000000001'::uuid, 'PROCTOR', 'EXAMINATION', NULL::uuid, TRUE, 'ASU Lead Proctor'),
        ('60000000-0000-4000-8000-000000000014'::uuid, '41000000-0000-4000-8000-000000000001'::uuid, 'PROCTOR', 'EXAMINATION', NULL::uuid, TRUE, 'ASU Proctor 2'),
        ('60000000-0000-4000-8000-000000000015'::uuid, '41000000-0000-4000-8000-000000000002'::uuid, 'PROCTOR', 'EXAMINATION', NULL::uuid, TRUE, 'HGU Proctor'),

        -- Students
        ('60000000-0000-4000-8000-000000000016'::uuid, '41000000-0000-4000-8000-000000000001'::uuid, 'STUDENT', 'EXAMINATION', NULL::uuid, TRUE, 'ASU Student 1'),
        ('60000000-0000-4000-8000-000000000017'::uuid, '41000000-0000-4000-8000-000000000001'::uuid, 'STUDENT', 'EXAMINATION', NULL::uuid, TRUE, 'ASU Student 2'),
        ('60000000-0000-4000-8000-000000000018'::uuid, '41000000-0000-4000-8000-000000000002'::uuid, 'STUDENT', 'EXAMINATION', NULL::uuid, TRUE, 'HGU Student 1')
),
inserted_assignments AS (
    INSERT INTO user_university_assignments (
        user_id, university_id, organisation_id, status, is_default, assigned_by, reason
    )
    SELECT DISTINCT
        m.user_id, m.university_id, u.organisation_id, 'ACTIVE', m.is_default,
        '30000000-0000-4000-8000-000000000001'::uuid, m.reason
    FROM mapping_input m
    JOIN universities u ON u.id = m.university_id
    WHERE NOT EXISTS (
        SELECT 1 FROM user_university_assignments existing
        WHERE existing.user_id = m.user_id
          AND existing.university_id = m.university_id
          AND existing.status IN ('ACTIVE', 'SUSPENDED')
    )
    RETURNING id, user_id, university_id, organisation_id
)
INSERT INTO user_university_role_assignments (
    assignment_id, user_id, university_id, organisation_id,
    role_id, scope_type, scope_ref_id, status, assigned_by
)
SELECT
    a.id, m.user_id, m.university_id, a.organisation_id,
    r.id, m.scope_type, m.scope_ref_id, 'ACTIVE',
    '30000000-0000-4000-8000-000000000001'::uuid
FROM mapping_input m
JOIN user_university_assignments a
  ON a.user_id = m.user_id AND a.university_id = m.university_id AND a.status = 'ACTIVE'
JOIN tenant_roles r
  ON r.code = m.role_code AND r.university_id IS NULL
WHERE NOT EXISTS (
    SELECT 1 FROM user_university_role_assignments existing
    WHERE existing.assignment_id = a.id
      AND existing.role_id = r.id
      AND existing.scope_type = m.scope_type
      AND COALESCE(existing.scope_ref_id, '00000000-0000-0000-0000-000000000000'::uuid)
        = COALESCE(m.scope_ref_id, '00000000-0000-0000-0000-000000000000'::uuid)
      AND existing.status = 'ACTIVE'
);

-- Verification query: inspect all active user-university-role mappings
SELECT a.user_id,
       u.code AS university_code,
       u.name AS university_name,
       r.code AS role_code,
       ura.scope_type,
       COALESCE(d.code, '-') AS department_code,
       a.is_default,
       a.status AS membership_status
FROM user_university_assignments a
JOIN universities u ON u.id = a.university_id
JOIN user_university_role_assignments ura ON ura.assignment_id = a.id AND ura.status = 'ACTIVE'
JOIN tenant_roles r ON r.id = ura.role_id
LEFT JOIN academic_departments d ON ura.scope_type = 'DEPARTMENT' AND d.id = ura.scope_ref_id
ORDER BY u.code, r.code, a.user_id;
