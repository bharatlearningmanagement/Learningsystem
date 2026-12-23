-- ============================================================================
-- SEPARATE & BALANCE MASTER DATA FOR BOTH UNIVERSITIES (ASU & HGU)
-- Idempotent: Safe to re-run without creating duplicates.
-- ============================================================================

SET search_path TO exam_management;

-- 1. Split the 12 unmapped legacy examinations evenly: 6 -> ASU, 6 -> HGU
WITH unmapped AS (
    SELECT id, row_number() OVER (ORDER BY created_at, id) AS rn
    FROM examinations
    WHERE university_id IS NULL AND deleted_at IS NULL
)
UPDATE examinations e
SET university_id = CASE
        WHEN u.rn % 2 = 1 THEN '41000000-0000-4000-8000-000000000001'::uuid  -- ASU
        ELSE                   '41000000-0000-4000-8000-000000000002'::uuid  -- HGU
    END,
    department_id = COALESCE(e.department_id, CASE
        WHEN u.rn % 2 = 1 THEN '42000000-0000-4000-8000-000000000001'::uuid  -- ASU CSE
        ELSE                   '42000000-0000-4000-8000-000000000005'::uuid  -- HGU IT
    END),
    academic_session_id = COALESCE(e.academic_session_id, CASE
        WHEN u.rn % 2 = 1 THEN '48000000-0000-4000-8000-000000000002'::uuid  -- ASU 2026-27
        ELSE                   '48000000-0000-4000-8000-000000000003'::uuid  -- HGU 2026-27
    END)
FROM unmapped u
WHERE e.id = u.id;

-- 2. Backfill monitoring_sessions & monitoring_incidents from parent examinations
UPDATE monitoring_sessions ms
SET university_id = e.university_id
FROM exam_attempts ea
JOIN examinations e ON e.id = ea.exam_id
WHERE ms.university_id IS NULL
  AND ms.attempt_id = ea.id
  AND e.university_id IS NOT NULL;

UPDATE monitoring_incidents mi
SET university_id = e.university_id
FROM exam_attempts ea
JOIN examinations e ON e.id = ea.exam_id
WHERE mi.university_id IS NULL
  AND mi.exam_attempt_id = ea.id
  AND e.university_id IS NOT NULL;

-- 3. Add balanced HGU academic master records so HGU feels complete independently
INSERT INTO academic_departments (id, organisation_id, university_id, code, name, description, status, created_by, updated_by) VALUES
    ('42000000-0000-4000-8000-000000000007', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000002', 'DSAI', 'Data Science & AI', 'Department of Analytics and Artificial Intelligence', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001')
ON CONFLICT (organisation_id, university_id, lower(code)) DO NOTHING;

INSERT INTO academic_sessions (
    id, organisation_id, university_id, session_code, session_name,
    start_date, end_date, is_current, status, created_by, updated_by
) VALUES
    ('48000000-0000-4000-8000-000000000004', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000002', '2025-26', 'Academic Session 2025-26', '2025-07-01', '2026-06-30', FALSE, 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001')
ON CONFLICT (organisation_id, university_id, lower(session_code)) DO NOTHING;

INSERT INTO programme_offerings (
    id, organisation_id, university_id, department_id, programme_id, specialisation_id,
    effective_from, status, created_by, updated_by
) VALUES
    ('47000000-0000-4000-8000-000000000004', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000002', '42000000-0000-4000-8000-000000000007', '45000000-0000-4000-8000-000000000003', '46000000-0000-4000-8000-000000000001', '2025-07-01', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001')
ON CONFLICT DO NOTHING;

INSERT INTO subjects (id, organisation_id, university_id, subject_code, subject_name, description, subject_type, default_credits, status, created_by, updated_by) VALUES
    ('4c000000-0000-4000-8000-000000000008', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000002', 'DS501', 'Applied Statistics',        'Probability and inference for analytics', 'THEORY',    4.00, 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('4c000000-0000-4000-8000-000000000009', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000002', 'DS502', 'Deep Learning Lab',         'Neural networks practical lab',         'LABORATORY', 2.00, 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001')
ON CONFLICT (organisation_id, university_id, lower(subject_code)) DO NOTHING;

-- Verification summary per university
SELECT COALESCE(u.code, 'UNMAPPED') AS uni,
       (SELECT COUNT(*) FROM academic_departments d WHERE d.university_id = u.id) AS depts,
       (SELECT COUNT(*) FROM programme_offerings po WHERE po.university_id = u.id) AS offerings,
       (SELECT COUNT(*) FROM academic_sessions s WHERE s.university_id = u.id) AS sessions,
       (SELECT COUNT(*) FROM subjects sub WHERE sub.university_id = u.id) AS subjects,
       (SELECT COUNT(*) FROM student_enrolments se WHERE se.university_id = u.id) AS enrolments,
       (SELECT COUNT(*) FROM examinations e WHERE e.university_id = u.id AND e.deleted_at IS NULL) AS exams
FROM universities u
UNION ALL
SELECT 'NULL_EXAM_UNI', 0, 0, 0, 0, 0, COUNT(*) FROM examinations WHERE university_id IS NULL AND deleted_at IS NULL
ORDER BY uni;
