-- ============================================================================
-- COMPLETE TAB-BY-TAB OPERATIONAL MASTER DATA SEED (IDEMPOTENT)
-- Companion to: master-data-seed.sql (run master-data-seed.sql FIRST!)
-- Populates every remaining tab visible in the Examination Management portal:
--   * Academic Structure  -> programme_phases
--   * Examinations        -> examinations (linked to all academic masters)
--   * Marks & Timeframes  -> exam_timeframes
--   * Question Bank       -> MCQ / Single-Choice questions + options
--   * Descriptive Qs      -> Short Answer / Long Answer / Descriptive questions
--   * Approvals           -> approval_workflows + approval_history
--   * Student Enrolments  -> student_enrolments
--   * Enrolments (Legacy) -> student_enrollments
-- ============================================================================

SET search_path TO exam_management;

-- ============================================================================
-- 1. ACADEMIC STRUCTURE: PROGRAMME PHASES
-- ============================================================================
INSERT INTO programme_phases (
    id, organisation_id, structure_id, sequence_no, phase_name,
    qualification_id, start_year, end_year, start_semester, end_semester,
    exit_qualification_allowed, status, created_by, updated_by
) VALUES
    ('52000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', 1, 'Foundation Engineering', '44000000-0000-4000-8000-000000000006', 1, 1, 1, 2, TRUE,  'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('52000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000001', 2, 'Core Computer Science',  '44000000-0000-4000-8000-000000000001', 2, 4, 3, 8, FALSE, 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'),
    ('52000000-0000-4000-8000-000000000003', '30000000-0000-4000-8000-000000000002', '49000000-0000-4000-8000-000000000002', 1, 'PG Core & Cloud Track',  '44000000-0000-4000-8000-000000000005', 1, 2, 1, 4, FALSE, 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001')
ON CONFLICT (structure_id, sequence_no) DO NOTHING;

-- ============================================================================
-- 2. EXAMINATIONS (LINKED TO UNIVERSITY, DEPT, SESSION, STRUCTURE, SCHEME)
-- ============================================================================
INSERT INTO examinations (
    id, organisation_id, exam_code, exam_name, description, category_id,
    exam_type, exam_mode, duration_minutes, passing_marks, passing_percentage,
    maximum_marks, paper_type, instructions, status, created_by,
    university_id, department_id, academic_session_id,
    programme_offering_id, programme_structure_id, semester_id,
    programme_subject_mapping_id, assessment_scheme_id
) VALUES
    (
        '53000000-0000-4000-8000-000000000001',
        '30000000-0000-4000-8000-000000000002',
        'ASU-CS101-2026',
        'CS101 Programming Fundamentals — Semester End',
        'Regular Semester 1 end examination for B.Tech CSE (AI & ML)',
        '40000000-0000-4000-8000-000000000001',
        'OBJECTIVE', 'ONLINE', 120, 40.00, 40.00, 100.00, 'THEORY',
        '<p>Attempt all compulsory sections. Maintain webcam visibility throughout.</p>',
        'DRAFT', '30000000-0000-4000-8000-000000000001',
        '41000000-0000-4000-8000-000000000001', '42000000-0000-4000-8000-000000000001',
        '48000000-0000-4000-8000-000000000002', '47000000-0000-4000-8000-000000000001',
        '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001',
        '4d000000-0000-4000-8000-000000000001', '4e000000-0000-4000-8000-000000000001'
    ),
    (
        '53000000-0000-4000-8000-000000000002',
        '30000000-0000-4000-8000-000000000002',
        'ASU-CS104-2026',
        'CS104 Programming Lab — Practical Assessment',
        'Hands-on coding lab evaluation for Semester 1',
        '40000000-0000-4000-8000-000000000003',
        'MIXED', 'ONLINE', 90, 20.00, 40.00, 50.00, 'PRACTICAL',
        '<p>Submit clean, compilable source code with test outputs.</p>',
        'READY_FOR_REVIEW', '30000000-0000-4000-8000-000000000001',
        '41000000-0000-4000-8000-000000000001', '42000000-0000-4000-8000-000000000001',
        '48000000-0000-4000-8000-000000000002', '47000000-0000-4000-8000-000000000001',
        '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001',
        '4d000000-0000-4000-8000-000000000002', '4e000000-0000-4000-8000-000000000002'
    ),
    (
        '53000000-0000-4000-8000-000000000003',
        '30000000-0000-4000-8000-000000000002',
        'HGU-IT501-2026',
        'IT501 Cloud Architecture — Mid-Semester Exam',
        'MCA Online mid-term cloud design evaluation',
        '40000000-0000-4000-8000-000000000002',
        'MIXED', 'ONLINE', 90, 40.00, 40.00, 100.00, 'THEORY',
        '<p>Complete device check prior to launching the exam window.</p>',
        'DRAFT', '30000000-0000-4000-8000-000000000001',
        '41000000-0000-4000-8000-000000000002', '42000000-0000-4000-8000-000000000005',
        '48000000-0000-4000-8000-000000000003', '47000000-0000-4000-8000-000000000003',
        '49000000-0000-4000-8000-000000000002', '4b000000-0000-4000-8000-000000000005',
        '4d000000-0000-4000-8000-000000000006', '4e000000-0000-4000-8000-000000000003'
    )
ON CONFLICT (organisation_id, exam_code) WHERE deleted_at IS NULL DO NOTHING;

-- ============================================================================
-- 3. MARKS & TIMEFRAMES: EXAM TIMEFRAMES
-- ============================================================================
INSERT INTO exam_timeframes (
    exam_id, organisation_id, registration_start_at, registration_end_at,
    entry_open_at, scheduled_start_at, scheduled_end_at, late_entry_cutoff_at,
    duration_minutes, submission_deadline_at, timezone, updated_by
) VALUES
    (
        '53000000-0000-4000-8000-000000000001',
        '30000000-0000-4000-8000-000000000002',
        '2027-01-01T04:00:00Z', '2027-01-20T18:00:00Z',
        '2027-02-01T04:15:00Z', '2027-02-01T04:30:00Z', '2027-02-01T06:30:00Z', '2027-02-01T04:45:00Z',
        120, '2027-02-01T06:40:00Z', 'Asia/Kolkata', '30000000-0000-4000-8000-000000000001'
    ),
    (
        '53000000-0000-4000-8000-000000000003',
        '30000000-0000-4000-8000-000000000002',
        '2027-01-05T04:00:00Z', '2027-01-25T18:00:00Z',
        '2027-02-10T09:15:00Z', '2027-02-10T09:30:00Z', '2027-02-10T11:00:00Z', '2027-02-10T09:40:00Z',
        90, '2027-02-10T11:10:00Z', 'Asia/Kolkata', '30000000-0000-4000-8000-000000000001'
    )
ON CONFLICT (exam_id) DO NOTHING;

-- ============================================================================
-- 4. QUESTION BANK (OBJECTIVE) & DESCRIPTIVE QUESTIONS
-- ============================================================================
INSERT INTO question_bank_questions (id, organisation_id, created_by) VALUES
    ('54000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000001'),
    ('54000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000001'),
    ('54000000-0000-4000-8000-000000000003', '30000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000001'),
    ('54000000-0000-4000-8000-000000000004', '30000000-0000-4000-8000-000000000002', '30000000-0000-4000-8000-000000000001')
ON CONFLICT (id) DO NOTHING;

-- Draft MCQ & Single Choice versions first (so options trigger allows INSERT)
INSERT INTO question_bank_versions (
    id, question_id, version_number, subject_id, difficulty, question_type,
    question_text, status, created_by, question_code, programme_subject_mapping_id, maximum_marks
) VALUES
    (
        '55000000-0000-4000-8000-000000000001',
        '54000000-0000-4000-8000-000000000001', 1,
        '4f000000-0000-4000-8000-000000000001', 'EASY', 'SINGLE_CHOICE',
        'What is the time complexity of binary search on a sorted array of n elements?',
        'DRAFT', '30000000-0000-4000-8000-000000000001',
        'CS101-MCQ-001', '4d000000-0000-4000-8000-000000000001', 2.00
    ),
    (
        '55000000-0000-4000-8000-000000000002',
        '54000000-0000-4000-8000-000000000002', 1,
        '4f000000-0000-4000-8000-000000000003', 'MEDIUM', 'MULTIPLE_CHOICE',
        'Which of the following are ACID properties of a relational database transaction?',
        'DRAFT', '30000000-0000-4000-8000-000000000001',
        'CS103-MCQ-001', '4d000000-0000-4000-8000-000000000004', 4.00
    )
ON CONFLICT (question_id, version_number) DO NOTHING;

INSERT INTO question_bank_options (id, version_id, option_order, option_text, is_correct) VALUES
    ('56000000-0000-4000-8000-000000000001', '55000000-0000-4000-8000-000000000001', 1, 'O(n)',       FALSE),
    ('56000000-0000-4000-8000-000000000002', '55000000-0000-4000-8000-000000000001', 2, 'O(log n)',   TRUE),
    ('56000000-0000-4000-8000-000000000003', '55000000-0000-4000-8000-000000000001', 3, 'O(n log n)', FALSE),
    ('56000000-0000-4000-8000-000000000004', '55000000-0000-4000-8000-000000000001', 4, 'O(1)',       FALSE),
    ('56000000-0000-4000-8000-000000000005', '55000000-0000-4000-8000-000000000002', 1, 'Atomicity',   TRUE),
    ('56000000-0000-4000-8000-000000000006', '55000000-0000-4000-8000-000000000002', 2, 'Consistency', TRUE),
    ('56000000-0000-4000-8000-000000000007', '55000000-0000-4000-8000-000000000002', 3, 'Scalability', FALSE),
    ('56000000-0000-4000-8000-000000000008', '55000000-0000-4000-8000-000000000002', 4, 'Durability',  TRUE)
ON CONFLICT (version_id, option_order) DO NOTHING;

-- Descriptive & Long Answer questions (Descriptive Qs tab)
INSERT INTO question_bank_versions (
    id, question_id, version_number, subject_id, difficulty, question_type,
    question_text, status, created_by, question_code, programme_subject_mapping_id,
    maximum_marks, expected_answer, evaluation_guidelines
) VALUES
    (
        '55000000-0000-4000-8000-000000000003',
        '54000000-0000-4000-8000-000000000003', 1,
        '4f000000-0000-4000-8000-000000000001', 'MEDIUM', 'SHORT_ANSWER',
        'Explain the difference between stack and heap memory allocation with one example each.',
        'DRAFT', '30000000-0000-4000-8000-000000000001',
        'CS101-DESC-001', '4d000000-0000-4000-8000-000000000001', 5.00,
        'Stack stores local primitives and call frames (LIFO, fast); heap stores dynamically allocated objects managed by GC.',
        'Award 2 marks for clear distinction, 2 marks for lifecycle/GC notes, 1 mark for valid example.'
    ),
    (
        '55000000-0000-4000-8000-000000000004',
        '54000000-0000-4000-8000-000000000004', 1,
        '4f000000-0000-4000-8000-000000000005', 'HARD', 'LONG_ANSWER',
        'Design a multi-tenant SaaS architecture for a university examination platform covering tenant isolation, RBAC, and evidence storage.',
        'DRAFT', '30000000-0000-4000-8000-000000000001',
        'IT501-DESC-001', '4d000000-0000-4000-8000-000000000006', 15.00,
        'Address shared-schema tenant_id/university_id isolation, scoped RBAC, JWT context validation, and tenant-prefixed object storage.',
        'Award 5 marks for data isolation, 5 marks for security/RBAC, 5 marks for proctoring evidence & scalability.'
    )
ON CONFLICT (question_id, version_number) DO NOTHING;

-- ============================================================================
-- 5. APPROVALS WORKFLOW TAB
-- ============================================================================
INSERT INTO approval_workflows (
    id, organisation_id, entity_type, entity_id, current_stage, status, submitted_by
) VALUES
    (
        '57000000-0000-4000-8000-000000000001',
        '30000000-0000-4000-8000-000000000002',
        'EXAMINATION', '53000000-0000-4000-8000-000000000002',
        'EXAM_CONTROLLER_REVIEW', 'IN_REVIEW', '30000000-0000-4000-8000-000000000001'
    ),
    (
        '57000000-0000-4000-8000-000000000002',
        '30000000-0000-4000-8000-000000000002',
        'QUESTION', '55000000-0000-4000-8000-000000000004',
        'DEPARTMENT_REVIEW', 'PENDING', '30000000-0000-4000-8000-000000000001'
    )
ON CONFLICT DO NOTHING;

INSERT INTO approval_history (
    id, organisation_id, workflow_id, from_stage, to_stage, action, actor_id, actor_role, remarks
) VALUES
    (
        '58000000-0000-4000-8000-000000000001',
        '30000000-0000-4000-8000-000000000002',
        '57000000-0000-4000-8000-000000000001',
        'FACULTY_DRAFT', 'EXAM_CONTROLLER_REVIEW', 'SUBMITTED',
        '30000000-0000-4000-8000-000000000001', 'EXAMINER',
        'Practical lab exam submitted for controller review.'
    ),
    (
        '58000000-0000-4000-8000-000000000002',
        '30000000-0000-4000-8000-000000000002',
        '57000000-0000-4000-8000-000000000002',
        'FACULTY_DRAFT', 'DEPARTMENT_REVIEW', 'SUBMITTED',
        '30000000-0000-4000-8000-000000000001', 'EXAMINER',
        'Long-answer architecture question submitted for HOD review.'
    )
ON CONFLICT (id) DO NOTHING;

-- ============================================================================
-- 6. STUDENT ENROLMENTS & LEGACY ENROLMENTS TABS
-- ============================================================================
INSERT INTO student_enrolments (
    id, organisation_id, student_id, enrolment_code, university_id,
    programme_offering_id, programme_structure_id, admission_session_id,
    admission_date, current_academic_year, current_semester_id,
    expected_completion_date, backlog_count, enrolment_status, created_by, updated_by
) VALUES
    (
        '59000000-0000-4000-8000-000000000001',
        '30000000-0000-4000-8000-000000000002',
        '60000000-0000-4000-8000-000000000016',
        'ASU-2026-CSE-0001',
        '41000000-0000-4000-8000-000000000001',
        '47000000-0000-4000-8000-000000000001',
        '49000000-0000-4000-8000-000000000001',
        '48000000-0000-4000-8000-000000000002',
        '2026-07-15', 1, '4b000000-0000-4000-8000-000000000001',
        '2030-06-30', 0, 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'
    ),
    (
        '59000000-0000-4000-8000-000000000002',
        '30000000-0000-4000-8000-000000000002',
        '60000000-0000-4000-8000-000000000018',
        'HGU-2026-MCA-0001',
        '41000000-0000-4000-8000-000000000002',
        '47000000-0000-4000-8000-000000000003',
        '49000000-0000-4000-8000-000000000002',
        '48000000-0000-4000-8000-000000000003',
        '2026-07-20', 1, '4b000000-0000-4000-8000-000000000005',
        '2028-06-30', 0, 'ACTIVE', '30000000-0000-4000-8000-000000000001', '30000000-0000-4000-8000-000000000001'
    )
ON CONFLICT (organisation_id, enrolment_code) DO NOTHING;

INSERT INTO student_enrollments (
    id, organisation_id, university_id, student_id, enrollment_number,
    institution_id, course_id, academic_year, semester, status, submitted_at
) VALUES
    (
        '5a000000-0000-4000-8000-000000000001',
        '30000000-0000-4000-8000-000000000002',
        '41000000-0000-4000-8000-000000000001',
        '60000000-0000-4000-8000-000000000016',
        'ENR-ASU-2026-001',
        '50000000-0000-4000-8000-000000000001',
        '51000000-0000-4000-8000-000000000001',
        '2026-2027', 1, 'SUBMITTED', CURRENT_TIMESTAMP
    ),
    (
        '5a000000-0000-4000-8000-000000000002',
        '30000000-0000-4000-8000-000000000002',
        '41000000-0000-4000-8000-000000000002',
        '60000000-0000-4000-8000-000000000018',
        'ENR-HGU-2026-001',
        '50000000-0000-4000-8000-000000000002',
        '51000000-0000-4000-8000-000000000003',
        '2026-2027', 1, 'UNDER_REVIEW', CURRENT_TIMESTAMP
    )
ON CONFLICT (enrollment_number) DO NOTHING;

-- Quick summary check across every portal tab
SELECT 'universities' AS tab_table, COUNT(*) FROM universities
UNION ALL SELECT 'academic_departments', COUNT(*) FROM academic_departments
UNION ALL SELECT 'programme_offerings', COUNT(*) FROM programme_offerings
UNION ALL SELECT 'programme_structures', COUNT(*) FROM programme_structures
UNION ALL SELECT 'programme_phases', COUNT(*) FROM programme_phases
UNION ALL SELECT 'academic_sessions', COUNT(*) FROM academic_sessions
UNION ALL SELECT 'subjects', COUNT(*) FROM subjects
UNION ALL SELECT 'assessment_schemes', COUNT(*) FROM assessment_schemes
UNION ALL SELECT 'examinations', COUNT(*) FROM examinations
UNION ALL SELECT 'exam_timeframes', COUNT(*) FROM exam_timeframes
UNION ALL SELECT 'question_bank_versions', COUNT(*) FROM question_bank_versions
UNION ALL SELECT 'approval_workflows', COUNT(*) FROM approval_workflows
UNION ALL SELECT 'student_enrolments', COUNT(*) FROM student_enrolments
UNION ALL SELECT 'student_enrollments', COUNT(*) FROM student_enrollments;
