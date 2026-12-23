-- ============================================================================
-- COMPLETE PROGRAMMES FOR ALL ACTIVE DEGREES (IDEMPOTENT)
-- Ensures BSC, PGDIP, and PHD degrees populate programmes in Programme Offerings
-- and Academic Masters dropdowns for all universities.
-- ============================================================================

SET search_path TO exam_management;

INSERT INTO programmes (
    id, organisation_id, degree_id, programme_type_id,
    code, name, description, status, created_by, updated_by
) VALUES
    -- BSC (Bachelor of Science) -> 44000000-0000-4000-8000-000000000002
    ('45000000-0000-4000-8000-000000000010', '30000000-0000-4000-8000-000000000002', '44000000-0000-4000-8000-000000000002', '43000000-0000-4000-8000-000000000001', 'BSC-CS',   'B.Sc Computer Science',    'Three-year undergraduate computer science programme',   'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('45000000-0000-4000-8000-000000000011', '30000000-0000-4000-8000-000000000002', '44000000-0000-4000-8000-000000000002', '43000000-0000-4000-8000-000000000001', 'BSC-MATH', 'B.Sc Mathematics',         'Three-year undergraduate pure & applied mathematics',   'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('45000000-0000-4000-8000-000000000012', '30000000-0000-4000-8000-000000000002', '44000000-0000-4000-8000-000000000002', '43000000-0000-4000-8000-000000000001', 'BSC-DS',   'B.Sc Data Science',        'Three-year undergraduate analytics & statistics',       'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),

    -- PGDIP (Postgraduate Diploma) -> 44000000-0000-4000-8000-000000000006
    ('45000000-0000-4000-8000-000000000013', '30000000-0000-4000-8000-000000000002', '44000000-0000-4000-8000-000000000006', '43000000-0000-4000-8000-000000000003', 'PGD-AIML', 'PG Diploma in AI & ML',    'One-year professional diploma in AI & ML',              'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('45000000-0000-4000-8000-000000000014', '30000000-0000-4000-8000-000000000002', '44000000-0000-4000-8000-000000000006', '43000000-0000-4000-8000-000000000002', 'PGD-CLD',  'PG Diploma in Cloud',      'One-year online diploma in cloud architecture',         'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),

    -- PHD (Doctor of Philosophy) -> 44000000-0000-4000-8000-000000000007
    ('45000000-0000-4000-8000-000000000015', '30000000-0000-4000-8000-000000000002', '44000000-0000-4000-8000-000000000007', '43000000-0000-4000-8000-000000000001', 'PHD-CS',   'Ph.D Computer Science',    'Doctoral research programme in computer science',       'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('45000000-0000-4000-8000-000000000016', '30000000-0000-4000-8000-000000000002', '44000000-0000-4000-8000-000000000007', '43000000-0000-4000-8000-000000000001', 'PHD-MGMT', 'Ph.D Management Studies',  'Doctoral research programme in management',             'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001')
ON CONFLICT DO NOTHING;

-- Verify every active degree now has at least one active programme
SELECT d.code, d.name, d.degree_level,
       COUNT(p.id) AS programme_count,
       string_agg(p.name, ', ' ORDER BY p.name) AS programmes
FROM degrees d
LEFT JOIN programmes p ON p.degree_id = d.id AND p.status = 'ACTIVE'
WHERE d.status = 'ACTIVE'
GROUP BY d.code, d.name, d.degree_level
ORDER BY d.degree_level, d.code;
