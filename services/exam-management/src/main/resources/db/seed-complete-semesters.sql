-- ============================================================================
-- COMPLETE 2-SEMESTERS-PER-YEAR HIERARCHY (IDEMPOTENT)
-- Rule: 1 year = 2 sems, 2 years = 4 sems, 3 years = 6 sems, 4 years = 8 sems.
-- ============================================================================

SET search_path TO exam_management;

-- Complete missing Academic Years for ASU B.Tech CSE (4 years = 8 semesters)
INSERT INTO academic_years (id, organisation_id, structure_id, year_number, year_name, status) VALUES
    ('4a000000-0000-4000-8000-000000000005', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', 3, 'Third Year',  'ACTIVE'),
    ('4a000000-0000-4000-8000-000000000006', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', 4, 'Fourth Year', 'ACTIVE')
ON CONFLICT (structure_id, year_number) DO NOTHING;

-- Complete missing Semesters 5-8 for ASU B.Tech CSE (4 years = 8 semesters)
INSERT INTO semesters (id, organisation_id, structure_id, academic_year_id, academic_year_number, semester_number, semester_name, status) VALUES
    ('4b000000-0000-4000-8000-000000000007', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', '4a000000-0000-4000-8000-000000000005', 3, 5, 'Semester 5', 'ACTIVE'),
    ('4b000000-0000-4000-8000-000000000008', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', '4a000000-0000-4000-8000-000000000005', 3, 6, 'Semester 6', 'ACTIVE'),
    ('4b000000-0000-4000-8000-000000000009', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', '4a000000-0000-4000-8000-000000000006', 4, 7, 'Semester 7', 'ACTIVE'),
    ('4b000000-0000-4000-8000-000000000010', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', '4a000000-0000-4000-8000-000000000006', 4, 8, 'Semester 8', 'ACTIVE')
ON CONFLICT (structure_id, semester_number) DO NOTHING;

-- Complete missing Semesters 3-4 for HGU MCA Online (2 years = 4 semesters)
INSERT INTO semesters (id, organisation_id, structure_id, academic_year_id, academic_year_number, semester_number, semester_name, status) VALUES
    ('4b000000-0000-4000-8000-000000000011', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000002', '4a000000-0000-4000-8000-000000000004', 2, 3, 'Semester 3', 'ACTIVE'),
    ('4b000000-0000-4000-8000-000000000012', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000002', '4a000000-0000-4000-8000-000000000004', 2, 4, 'Semester 4', 'ACTIVE')
ON CONFLICT (structure_id, semester_number) DO NOTHING;

-- Also add 3-year (6-semester) structure for HGU M.Sc Data Science? Keep 2-year consistent;
-- Verify totals match rule: total_semesters = total_duration_years * 2
SELECT ps.id AS structure_id,
       u.code AS university,
       p.name AS programme,
       ps.total_duration_years AS years,
       ps.total_semesters AS expected_sems,
       (SELECT COUNT(*) FROM academic_years ay WHERE ay.structure_id = ps.id) AS actual_years,
       (SELECT COUNT(*) FROM semesters s WHERE s.structure_id = ps.id) AS actual_sems
FROM programme_structures ps
JOIN programme_offerings po ON po.id = ps.programme_offering_id
JOIN universities u ON u.id = po.university_id
JOIN programmes p ON p.id = po.programme_id
ORDER BY u.code, p.name;
