-- ============================================================================
-- COMPLETE MULTI-TENANT MASTER DATA SEED (IDEMPOTENT)
-- Purpose: Populate all dropdowns, academic hierarchies, exam categories,
--          assessment schemes, subscriptions, and sample university branding
--          so every tab and workflow in the application works end-to-end.
-- Usage:   psql -U postgres -d exam_db -v ON_ERROR_STOP=1 -f master-data-seed.sql
-- Safe:    Uses deterministic UUIDs and ON CONFLICT DO NOTHING / WHERE NOT EXISTS.
--          Does NOT delete or modify existing application data.
-- ============================================================================

SET search_path TO exam_management;

-- Fixed IDs matching auth-service default organisation (application.yml)
-- Organisation ID : 30000000-0000-4000-8000-000000000002
-- Seed Actor ID   : 30000000-0000-4000-8000-000000000001

-- ============================================================================
-- 1. EXAM CATEGORIES (GLOBAL DROPDOWN)
-- ============================================================================
INSERT INTO exam_categories (id, category_code, category_name, description, is_active) VALUES
    ('40000000-0000-4000-8000-000000000001', 'SEM_END',     'Semester End Examination',   'Regular end-of-semester university examination', TRUE),
    ('40000000-0000-4000-8000-000000000002', 'MID_SEM',     'Mid-Semester Examination',   'Internal mid-term assessment', TRUE),
    ('40000000-0000-4000-8000-000000000003', 'PRACTICAL',   'Practical / Lab Exam',       'Hands-on laboratory or practical evaluation', TRUE),
    ('40000000-0000-4000-8000-000000000004', 'VIVA',        'Viva Voce / Oral Exam',      'Oral defense and project viva examination', TRUE),
    ('40000000-0000-4000-8000-000000000005', 'ENTRANCE',    'Entrance Test',              'University admission and screening test', TRUE),
    ('40000000-0000-4000-8000-000000000006', 'SUPP',        'Supplementary / Backlog',    'Re-appear and backlog clearance examination', TRUE),
    ('40000000-0000-4000-8000-000000000007', 'CERT',        'Certification Assessment',   'Short-term skill or certificate assessment', TRUE),
    ('40000000-0000-4000-8000-000000000008', 'MOCK',        'Mock / Practice Exam',       'Dry-run practice examination for candidates', TRUE)
ON CONFLICT (category_code) DO NOTHING;

-- ============================================================================
-- 2. UNIVERSITIES (TENANT ROOTS) + BRANDING + SUBSCRIPTIONS
-- ============================================================================
INSERT INTO universities (
    id, organisation_id, tenant_key, code, name, short_name, legal_name,
    university_type, established_year, accreditation_body, accreditation_grade,
    registration_number, website_url, email, phone,
    address_line1, city, state, postal_code, country, timezone,
    is_default, status, activated_at, settings_json, feature_flags_json,
    created_by, updated_by
) VALUES
    (
        '41000000-0000-4000-8000-000000000001',
        '30000000-0000-4000-8000-000000000002',
        'apex-state-uni',
        'ASU',
        'Apex State University',
        'Apex Uni',
        'Apex State University Act 2005',
        'STATE', 2005, 'NAAC', 'A+',
        'REG-ASU-2005', 'https://apexstate.edu.example', 'exams@apexstate.edu.example', '+91-11-40001001',
        'University Campus Road, Sector 14', 'New Delhi', 'Delhi', '110001', 'India', 'Asia/Kolkata',
        TRUE, 'ACTIVE', CURRENT_TIMESTAMP,
        '{"gradingScale":"10-POINT-CGPA","allowBacklogExams":true,"defaultLateEntryMinutes":15}'::jsonb,
        '{"aiProctoring":true,"videoRecording":true,"admitCardVerification":true,"roomInspection":true}'::jsonb,
        '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'
    ),
    (
        '41000000-0000-4000-8000-000000000002',
        '30000000-0000-4000-8000-000000000002',
        'horizon-global-uni',
        'HGU',
        'Horizon Global University',
        'Horizon Uni',
        'Horizon Global University Foundation',
        'PRIVATE', 2012, 'NAAC', 'A',
        'REG-HGU-2012', 'https://horizonglobal.edu.example', 'controller@horizonglobal.edu.example', '+91-80-50002002',
        'Tech Park Boulevard, Phase 2', 'Bengaluru', 'Karnataka', '560100', 'India', 'Asia/Kolkata',
        FALSE, 'ACTIVE', CURRENT_TIMESTAMP,
        '{"gradingScale":"PERCENTAGE","allowBacklogExams":true,"defaultLateEntryMinutes":10}'::jsonb,
        '{"aiProctoring":false,"videoRecording":true,"admitCardVerification":true,"roomInspection":false}'::jsonb,
        '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'
    )
ON CONFLICT (organisation_id, lower(code)) DO NOTHING;

-- Branding for both universities (1:1 with universities)
INSERT INTO university_branding (
    university_id, organisation_id, display_title, tagline,
    primary_color, secondary_color, accent_color,
    document_header_text, document_footer_text,
    admit_card_footer_note, marksheet_footer_note,
    signatory_name, signatory_designation,
    support_email, support_phone,
    examination_instructions, notification_templates_json, updated_by
) VALUES
    (
        '41000000-0000-4000-8000-000000000001',
        '30000000-0000-4000-8000-000000000002',
        'Apex State University — Exam Portal',
        'Excellence in Higher Education & Fair Assessment',
        '#1E3A5F', '#0F766E', '#D97706',
        'APEX STATE UNIVERSITY, NEW DELHI',
        'Official Examination Document — Computer Generated',
        'Carry a valid Photo ID and Admit Card. Keep webcam and microphone enabled for online exams.',
        'Results are subject to verification by the Controller of Examinations.',
        'Dr. A. K. Verma', 'Controller of Examinations',
        'support@apexstate.edu.example', '+91-11-40001009',
        '<p>1. Login 15 minutes before the scheduled start time.</p><p>2. Do not switch tabs or exit fullscreen mode.</p>',
        '{"examPublished":"Your examination {{examName}} has been published.","resultPublished":"Results for {{examName}} are now available."}'::jsonb,
        '30000000-0000-4000-8000-000000000001'
    ),
    (
        '41000000-0000-4000-8000-000000000002',
        '30000000-0000-4000-8000-000000000002',
        'Horizon Global University — Assessment Hub',
        'Innovation, Integrity, Global Standards',
        '#0F4C81', '#047857', '#B45309',
        'HORIZON GLOBAL UNIVERSITY, BENGALURU',
        'Verified Digital Transcript & Examination Record',
        'Ensure stable broadband connectivity before launching the examination window.',
        'Grades follow the university percentage equivalence table.',
        'Prof. M. R. Rao', 'Registrar (Examinations)',
        'helpdesk@horizonglobal.edu.example', '+91-80-50002009',
        '<p>1. Complete device readiness check prior to starting.</p><p>2. Contact the proctor chat for technical interruptions.</p>',
        '{"examPublished":"New assessment {{examName}} is scheduled.","resultPublished":"Your scorecard for {{examName}} is ready."}'::jsonb,
        '30000000-0000-4000-8000-000000000001'
    )
ON CONFLICT (university_id) DO NOTHING;

-- Assign SaaS Subscriptions
INSERT INTO university_subscriptions (university_id, organisation_id, plan_id, status, assigned_by)
SELECT '41000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', p.id, 'ACTIVE', '30000000-0000-4000-8000-000000000001'
FROM subscription_plans p WHERE p.code = 'ENTERPRISE'
ON CONFLICT (university_id) DO NOTHING;

INSERT INTO university_subscriptions (university_id, organisation_id, plan_id, status, assigned_by)
SELECT '41000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', p.id, 'ACTIVE', '30000000-0000-4000-8000-000000000001'
FROM subscription_plans p WHERE p.code = 'PROFESSIONAL'
ON CONFLICT (university_id) DO NOTHING;

-- ============================================================================
-- 3. ACADEMIC DEPARTMENTS (UNIVERSITY-SCOPED DROPDOWNS)
-- ============================================================================
INSERT INTO academic_departments (id, organisation_id, university_id, code, name, description, status, created_by, updated_by) VALUES
    -- Apex State University
    ('42000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001', 'CSE',  'Computer Science & Engineering', 'School of Computing and Software Engineering', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('42000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001', 'ECE',  'Electronics & Communication',    'Department of Electronics and Telecom',        'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('42000000-0000-4000-8000-000000000003', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001', 'MGMT', 'Management Studies',             'School of Business & Management',              'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('42000000-0000-4000-8000-000000000004', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001', 'MATH', 'Mathematics & Data Science',     'Department of Applied Mathematics',            'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    -- Horizon Global University
    ('42000000-0000-4000-8000-000000000005', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000002', 'IT',   'Information Technology',         'Faculty of IT & Cloud Systems',                'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('42000000-0000-4000-8000-000000000006', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000002', 'FIN',  'Commerce & Finance',             'School of Accounting and Fintech',             'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001')
ON CONFLICT (organisation_id, university_id, lower(code)) DO NOTHING;

-- ============================================================================
-- 4. PROGRAMME TYPES, DEGREES, PROGRAMMES & SPECIALISATIONS
-- ============================================================================
INSERT INTO programme_types (id, organisation_id, code, name, description, is_integrated, status, created_by, updated_by) VALUES
    ('43000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', 'REGULAR',      'Regular Full-Time',  'On-campus full-time degree programme', FALSE, 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('43000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', 'ONLINE',       'Online / Distance',  'Remote/hybrid delivery programme',     FALSE, 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('43000000-0000-4000-8000-000000000003', '30000000-0000-4000-8000-000000000002', 'PROFESSIONAL', 'Professional',       'Executive/professional qualification', FALSE, 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('43000000-0000-4000-8000-000000000004', '30000000-0000-4000-8000-000000000002', 'INTEGRATED',   'Integrated Dual',    'Combined UG+PG integrated track',      TRUE,  'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001')
ON CONFLICT (organisation_id, lower(code)) DO NOTHING;

INSERT INTO degrees (id, organisation_id, code, name, degree_level, description, status, created_by, updated_by) VALUES
    ('44000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', 'BTECH',   'Bachelor of Technology',           'UNDERGRADUATE', '4-year undergraduate engineering degree', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('44000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', 'BSC',     'Bachelor of Science',              'UNDERGRADUATE', '3-year undergraduate science degree',     'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('44000000-0000-4000-8000-000000000003', '30000000-0000-4000-8000-000000000002', 'MSC',     'Master of Science',                'POSTGRADUATE',  '2-year postgraduate science degree',      'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('44000000-0000-4000-8000-000000000004', '30000000-0000-4000-8000-000000000002', 'MBA',     'Master of Business Administration','POSTGRADUATE',  '2-year postgraduate management degree',   'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('44000000-0000-4000-8000-000000000005', '30000000-0000-4000-8000-000000000002', 'MCA',     'Master of Computer Applications',  'POSTGRADUATE',  '2-year postgraduate computing degree',    'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('44000000-0000-4000-8000-000000000006', '30000000-0000-4000-8000-000000000002', 'PGDIP',   'Postgraduate Diploma',             'DIPLOMA',       '1-year postgraduate diploma',             'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('44000000-0000-4000-8000-000000000007', '30000000-0000-4000-8000-000000000002', 'PHD',     'Doctor of Philosophy',             'DOCTORAL',      'Doctoral research programme',             'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001')
ON CONFLICT (organisation_id, lower(code)) DO NOTHING;

INSERT INTO programmes (id, organisation_id, degree_id, programme_type_id, code, name, description, status, created_by, updated_by) VALUES
    ('45000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', '44000000-0000-4000-8000-000000000001', '43000000-0000-4000-8000-000000000001', 'BTECH-CSE', 'B.Tech Computer Science',       'Undergraduate engineering in computer science', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('45000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', '44000000-0000-4000-8000-000000000001', '43000000-0000-4000-8000-000000000001', 'BTECH-ECE', 'B.Tech Electronics',            'Undergraduate engineering in electronics',      'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('45000000-0000-4000-8000-000000000003', '30000000-0000-4000-8000-000000000002', '44000000-0000-4000-8000-000000000003', '43000000-0000-4000-8000-000000000001', 'MSC-DS',    'M.Sc Data Science',             'Postgraduate programme in data science',        'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('45000000-0000-4000-8000-000000000004', '30000000-0000-4000-8000-000000000002', '44000000-0000-4000-8000-000000000004', '43000000-0000-4000-8000-000000000003', 'MBA-EXEC',  'MBA Executive',                 'Professional business management programme',    'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('45000000-0000-4000-8000-000000000005', '30000000-0000-4000-8000-000000000002', '44000000-0000-4000-8000-000000000005', '43000000-0000-4000-8000-000000000002', 'MCA-ONL',   'MCA Online',                    'Online master of computer applications',        'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001')
ON CONFLICT (organisation_id, lower(code)) DO NOTHING;

INSERT INTO specialisations (id, organisation_id, code, name, description, status, created_by, updated_by) VALUES
    ('46000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', 'AI-ML',   'Artificial Intelligence & ML', 'Machine learning, deep learning, and NLP', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('46000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', 'CLOUD',   'Cloud Computing & DevOps',     'Distributed systems and cloud native ops', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('46000000-0000-4000-8000-000000000003', '30000000-0000-4000-8000-000000000002', 'CYBER',   'Cybersecurity',                'Information security and cryptography',    'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('46000000-0000-4000-8000-000000000004', '30000000-0000-4000-8000-000000000002', 'FINTECH', 'Financial Technology',         'Digital banking, risk, and analytics',     'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('46000000-0000-4000-8000-000000000005', '30000000-0000-4000-8000-000000000002', 'CORE',    'General / Core Track',         'Standard core curriculum without elective', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001')
ON CONFLICT (organisation_id, lower(code)) DO NOTHING;

-- ============================================================================
-- 5. PROGRAMME OFFERINGS (UNIVERSITY + DEPT + PROGRAMME + SPECIALISATION)
-- ============================================================================
INSERT INTO programme_offerings (
    id, organisation_id, university_id, department_id, programme_id, specialisation_id,
    effective_from, status, created_by, updated_by
) VALUES
    ('47000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001', '42000000-0000-4000-8000-000000000001', '45000000-0000-4000-8000-000000000001', '46000000-0000-4000-8000-000000000001', '2025-07-01', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('47000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001', '42000000-0000-4000-8000-000000000003', '45000000-0000-4000-8000-000000000004', '46000000-0000-4000-8000-000000000004', '2025-07-01', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('47000000-0000-4000-8000-000000000003', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000002', '42000000-0000-4000-8000-000000000005', '45000000-0000-4000-8000-000000000005', '46000000-0000-4000-8000-000000000002', '2025-07-01', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001')
ON CONFLICT DO NOTHING;

-- ============================================================================
-- 6. ACADEMIC SESSIONS, STRUCTURES, PHASES, YEARS & SEMESTERS
-- ============================================================================
INSERT INTO academic_sessions (
    id, organisation_id, university_id, session_code, session_name,
    start_date, end_date, is_current, status, created_by, updated_by
) VALUES
    ('48000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001', '2025-26', 'Academic Session 2025-26', '2025-07-01', '2026-06-30', FALSE, 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('48000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001', '2026-27', 'Academic Session 2026-27', '2026-07-01', '2027-06-30', TRUE,  'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('48000000-0000-4000-8000-000000000003', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000002', '2026-27', 'Academic Session 2026-27', '2026-07-01', '2027-06-30', TRUE,  'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001')
ON CONFLICT (organisation_id, university_id, lower(session_code)) DO NOTHING;

INSERT INTO programme_structures (
    id, organisation_id, programme_offering_id, structure_version,
    total_duration_years, total_semesters, academic_pattern,
    effective_from, status, created_by, updated_by
) VALUES
    ('49000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', '47000000-0000-4000-8000-000000000001', 1, 4, 8, 'SEMESTER', '2025-07-01', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('49000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', '47000000-0000-4000-8000-000000000003', 1, 2, 4, 'SEMESTER', '2025-07-01', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001')
ON CONFLICT (organisation_id, programme_offering_id, structure_version) DO NOTHING;

INSERT INTO academic_years (id, organisation_id, structure_id, year_number, year_name, status) VALUES
    ('4a000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', 1, 'First Year',  'ACTIVE'),
    ('4a000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', 2, 'Second Year', 'ACTIVE'),
    ('4a000000-0000-4000-8000-000000000003', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000002', 1, 'First Year',  'ACTIVE'),
    ('4a000000-0000-4000-8000-000000000004', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000002', 2, 'Second Year', 'ACTIVE')
ON CONFLICT (structure_id, year_number) DO NOTHING;

INSERT INTO semesters (id, organisation_id, structure_id, academic_year_id, academic_year_number, semester_number, semester_name, status) VALUES
    ('4b000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', '4a000000-0000-4000-8000-000000000001', 1, 1, 'Semester 1', 'ACTIVE'),
    ('4b000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', '4a000000-0000-4000-8000-000000000001', 1, 2, 'Semester 2', 'ACTIVE'),
    ('4b000000-0000-4000-8000-000000000003', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', '4a000000-0000-4000-8000-000000000002', 2, 3, 'Semester 3', 'ACTIVE'),
    ('4b000000-0000-4000-8000-000000000004', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', '4a000000-0000-4000-8000-000000000002', 2, 4, 'Semester 4', 'ACTIVE'),
    ('4b000000-0000-4000-8000-000000000005', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000002', '4a000000-0000-4000-8000-000000000003', 1, 1, 'Semester 1', 'ACTIVE'),
    ('4b000000-0000-4000-8000-000000000006', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000002', '4a000000-0000-4000-8000-000000000003', 1, 2, 'Semester 2', 'ACTIVE')
ON CONFLICT (structure_id, semester_number) DO NOTHING;

-- ============================================================================
-- 7. SUBJECTS & PROGRAMME-SUBJECT MAPPINGS
-- ============================================================================
INSERT INTO subjects (id, organisation_id, university_id, subject_code, subject_name, description, subject_type, default_credits, status, created_by, updated_by) VALUES
    ('4c000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001', 'CS101', 'Programming Fundamentals',    'Core problem solving and programming',  'THEORY',     4.00, 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('4c000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001', 'CS102', 'Data Structures & Algorithms','Arrays, trees, graphs, and complexity', 'THEORY',     4.00, 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('4c000000-0000-4000-8000-000000000003', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001', 'CS103', 'Database Management Systems', 'Relational algebra, SQL, transactions', 'THEORY',     4.00, 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('4c000000-0000-4000-8000-000000000004', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001', 'CS104', 'Programming Lab',             'Hands-on coding laboratory',            'LABORATORY', 2.00, 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('4c000000-0000-4000-8000-000000000005', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001', 'AI201', 'Machine Learning Foundations','Supervised & unsupervised learning',    'ELECTIVE',   3.00, 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('4c000000-0000-4000-8000-000000000006', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000002', 'IT501', 'Cloud Architecture',          'Scalable cloud design patterns',        'THEORY',     4.00, 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('4c000000-0000-4000-8000-000000000007', '30000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000002', 'IT502', 'Enterprise Java & Spring',    'Backend APIs and security',             'THEORY',     4.00, 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001')
ON CONFLICT (organisation_id, university_id, lower(subject_code)) DO NOTHING;

INSERT INTO programme_subject_mappings (
    id, organisation_id, programme_structure_id, semester_id, subject_id,
    credits, is_mandatory, mapping_version, effective_from, status, created_by, updated_by
) VALUES
    ('4d000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000001', 4.00, TRUE,  1, '2025-07-01', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('4d000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000004', 2.00, TRUE,  1, '2025-07-01', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('4d000000-0000-4000-8000-000000000003', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000002', '4c000000-0000-4000-8000-000000000002', 4.00, TRUE,  1, '2025-07-01', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('4d000000-0000-4000-8000-000000000004', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000003', '4c000000-0000-4000-8000-000000000003', 4.00, TRUE,  1, '2025-07-01', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('4d000000-0000-4000-8000-000000000005', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000004', '4c000000-0000-4000-8000-000000000005', 3.00, FALSE, 1, '2025-07-01', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('4d000000-0000-4000-8000-000000000006', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000002', '4b000000-0000-4000-8000-000000000005', '4c000000-0000-4000-8000-000000000006', 4.00, TRUE,  1, '2025-07-01', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('4d000000-0000-4000-8000-000000000007', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000002', '4b000000-0000-4000-8000-000000000006', '4c000000-0000-4000-8000-000000000007', 4.00, TRUE,  1, '2025-07-01', 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001')
ON CONFLICT DO NOTHING;

-- ============================================================================
-- 8. ASSESSMENT SCHEMES (MARKS DISTRIBUTION)
-- ============================================================================
INSERT INTO assessment_schemes (
    id, organisation_id, programme_structure_id, programme_subject_mapping_id,
    scheme_version, maximum_marks, passing_marks,
    theory_marks, practical_marks, internal_marks, external_marks,
    effective_from, status, approved_by, approved_at, created_by, updated_by
) VALUES
    ('4e000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', '4d000000-0000-4000-8000-000000000001', 1, 100.00, 40.00, 70.00, 0.00,  30.00, 0.00, '2025-07-01', 'APPROVED', '30000000-0000-4000-8000-000000000001', CURRENT_TIMESTAMP, '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('4e000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', '4d000000-0000-4000-8000-000000000002', 1, 50.00,  20.00, 0.00,  30.00, 20.00, 0.00, '2025-07-01', 'APPROVED', '30000000-0000-4000-8000-000000000001', CURRENT_TIMESTAMP, '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('4e000000-0000-4000-8000-000000000003', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000002', '4d000000-0000-4000-8000-000000000006', 1, 100.00, 40.00, 60.00, 0.00,  20.00, 20.00,'2025-07-01', 'APPROVED', '30000000-0000-4000-8000-000000000001', CURRENT_TIMESTAMP, '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001')
ON CONFLICT (organisation_id, programme_subject_mapping_id, scheme_version) DO NOTHING;

-- ============================================================================
-- 9. QUESTION BANK SUBJECTS (DROPDOWN)
-- ============================================================================
INSERT INTO question_bank_subjects (id, organisation_id, name) VALUES
    ('4f000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', 'Programming Fundamentals'),
    ('4f000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', 'Data Structures & Algorithms'),
    ('4f000000-0000-4000-8000-000000000003', '30000000-0000-4000-8000-000000000002', 'Database Management Systems'),
    ('4f000000-0000-4000-8000-000000000004', '30000000-0000-4000-8000-000000000002', 'Machine Learning Foundations'),
    ('4f000000-0000-4000-8000-000000000005', '30000000-0000-4000-8000-000000000002', 'Cloud Architecture'),
    ('4f000000-0000-4000-8000-000000000006', '30000000-0000-4000-8000-000000000002', 'Enterprise Java & Spring')
ON CONFLICT (organisation_id, lower(name)) DO NOTHING;

-- ============================================================================
-- 10. ENROLLMENT CATALOG (LEGACY V13 DROPDOWNS)
-- ============================================================================
INSERT INTO enrollment_institutions (id, organisation_id, name, created_by) VALUES
    ('50000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', 'Apex State University',     '30000000-0000-4000-8000-000000000001'),
    ('50000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', 'Horizon Global University', '30000000-0000-4000-8000-000000000001')
ON CONFLICT (organisation_id, lower(name)) DO NOTHING;

INSERT INTO enrollment_courses (id, organisation_id, institution_id, name, created_by) VALUES
    ('51000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', '50000000-0000-4000-8000-000000000001', 'B.Tech Computer Science', '30000000-0000-4000-8000-000000000001'),
    ('51000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', '50000000-0000-4000-8000-000000000001', 'MBA Executive',           '30000000-0000-4000-8000-000000000001'),
    ('51000000-0000-4000-8000-000000000003', '30000000-0000-4000-8000-000000000002', '50000000-0000-4000-8000-000000000002', 'MCA Online',              '30000000-0000-4000-8000-000000000001')
ON CONFLICT (organisation_id, institution_id, lower(name)) DO NOTHING;
