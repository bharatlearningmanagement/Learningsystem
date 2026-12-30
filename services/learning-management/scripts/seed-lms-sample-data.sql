-- =========================================================================
-- EMUMS Learning Management Service — Idempotent Sample Verification Data
-- Uses REAL university, enrolment, programme_structure, semester, subject,
-- and user UUIDs verified from exam_db, role_db, and auth_db (2026-12-30).
-- Safe to re-run (ON CONFLICT DO NOTHING).
-- =========================================================================

SET search_path TO learning_management;

-- =========================================================================
-- UNIVERSITY 1 (ASU / IIMT University, Meerut): 41000000-...-0001
-- Creator:  146a7525-cb61-4463-9680-104e99228f80 (DEPARTMENT_ADMIN)
-- Approver: d48e90bd-28d4-4c21-8bb7-ba4551160c18 (DEPARTMENT_ADMIN)
-- Reviewer: 1ded1d2c-c438-496c-83f7-6877bcdefe7e (DEPARTMENT_ADMIN / ECE Dept Admin)
-- =========================================================================

-- 1. Student LMS Access Records (ACTIVE + HOLD to verify access gate)
INSERT INTO lms_student_access (
    id, university_id, student_id, enrolment_id, enrolment_code, admission_ref,
    programme_structure_id, semester_id, access_status, hold_reason,
    activated_by, activated_at, created_by, updated_by
) VALUES
    ('71000000-0000-4000-8000-000000000001', '41000000-0000-4000-8000-000000000001',
     '0297cb25-cd63-4daf-aad7-854471f36757', '2c0c8eb8-9a1d-416e-bb90-cc50ef51804a',
     'ASU-2026-CSE-0002', 'ADM-2026-0002',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001',
     'ACTIVE', NULL,
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18', NOW() - INTERVAL '10 days',
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18', 'd48e90bd-28d4-4c21-8bb7-ba4551160c18'),
    ('71000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001',
     '0934825b-04a5-4842-a7eb-4b0b092245e5', 'c72e546a-98e4-4d3a-99f8-973be942c268',
     'ASU-2026-CSE-0003', 'ADM-2026-0003',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001',
     'ACTIVE', NULL,
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18', NOW() - INTERVAL '9 days',
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18', 'd48e90bd-28d4-4c21-8bb7-ba4551160c18'),
    ('71000000-0000-4000-8000-000000000003', '41000000-0000-4000-8000-000000000001',
     '31b4b8ec-6818-42b3-af92-3a7d4586898e', 'e7cfccbe-1e54-4525-a9fe-62eb7d870dfc',
     'ASU-2026-CSE-0004', 'ADM-2026-0004',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001',
     'HOLD', 'First-semester fee reconciliation pending',
     NULL, NULL,
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18', 'd48e90bd-28d4-4c21-8bb7-ba4551160c18')
ON CONFLICT (id) DO NOTHING;

-- 2. Self-Learning Material (all approval lifecycle stages!)
INSERT INTO slm_materials (
    id, university_id, programme_structure_id, semester_id, subject_id,
    slm_code, title, description, material_format, edition_label,
    approval_status, review_remarks,
    created_by, submitted_by, submitted_at, reviewed_by, approved_by, approved_at, updated_by
) VALUES
    ('72000000-0000-4000-8000-000000000001', '41000000-0000-4000-8000-000000000001',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000001',
     'SLM-CS101-V1', 'Programming Fundamentals — Complete Self-Learning Block 1',
     'Covers C/Java basics, control flow, modular design, debugging, and worked self-check exercises.',
     'HYBRID', '1.0', 'APPROVED', 'Verified against syllabus and approved for student distribution.',
     '146a7525-cb61-4463-9680-104e99228f80', '146a7525-cb61-4463-9680-104e99228f80', NOW() - INTERVAL '8 days',
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18', 'd48e90bd-28d4-4c21-8bb7-ba4551160c18', NOW() - INTERVAL '7 days',
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18'),
    ('72000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000004',
     'SLM-CS104-LAB', 'Programming Lab Manual — Experiments 1 to 10',
     'Step-by-step lab exercises, sample inputs/outputs, viva questions, and grading rubric.',
     'DIGITAL', '1.0', 'APPROVED', 'Approved for digital download.',
     '146a7525-cb61-4463-9680-104e99228f80', '146a7525-cb61-4463-9680-104e99228f80', NOW() - INTERVAL '6 days',
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18', 'd48e90bd-28d4-4c21-8bb7-ba4551160c18', NOW() - INTERVAL '5 days',
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18'),
    ('72000000-0000-4000-8000-000000000003', '41000000-0000-4000-8000-000000000001',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000001',
     'SLM-CS101-V2', 'Programming Fundamentals — Block 2: Arrays & Pointers',
     'Deep dive into memory layout, arrays, strings, structures, and recursion.',
     'PRINT', '2.0', 'SUBMITTED', 'Ready for department approval.',
     '146a7525-cb61-4463-9680-104e99228f80', '146a7525-cb61-4463-9680-104e99228f80', NOW() - INTERVAL '1 day',
     NULL, NULL, NULL,
     '146a7525-cb61-4463-9680-104e99228f80'),
    ('72000000-0000-4000-8000-000000000004', '41000000-0000-4000-8000-000000000001',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000004',
     'SLM-CS104-WK', 'Programming Lab — Supplementary Problem Set',
     'Extra competitive-style debugging and logic challenges for fast learners.',
     'DIGITAL', '1.1', 'RETURNED_FOR_CORRECTION', 'Please add expected output screenshots for Exercise 4 and 6.',
     '146a7525-cb61-4463-9680-104e99228f80', '146a7525-cb61-4463-9680-104e99228f80', NOW() - INTERVAL '4 days',
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18', NULL, NULL,
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18'),
    ('72000000-0000-4000-8000-000000000005', '41000000-0000-4000-8000-000000000001',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000001',
     'SLM-CS101-V3', 'Programming Fundamentals — Block 3: File Handling (Draft)',
     'Working draft covering file streams, serialization, and exception handling.',
     'DIGITAL', '0.9', 'DRAFT', NULL,
     '146a7525-cb61-4463-9680-104e99228f80', NULL, NULL, NULL, NULL, NULL,
     '146a7525-cb61-4463-9680-104e99228f80')
ON CONFLICT (id) DO NOTHING;

-- 3. SLM Approval History (append-only; creator != approver)
INSERT INTO lms_approval_history (
    id, university_id, entity_type, entity_id, from_status, to_status,
    action, actor_id, actor_role, remarks, occurred_at
) VALUES
    ('73000000-0000-4000-8000-000000000001', '41000000-0000-4000-8000-000000000001',
     'SLM', '72000000-0000-4000-8000-000000000001', NULL, 'DRAFT',
     'CREATE', '146a7525-cb61-4463-9680-104e99228f80', 'DEPARTMENT_ADMIN', 'Initial SLM Block 1 created', NOW() - INTERVAL '9 days'),
    ('73000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001',
     'SLM', '72000000-0000-4000-8000-000000000001', 'DRAFT', 'SUBMITTED',
     'SUBMIT', '146a7525-cb61-4463-9680-104e99228f80', 'DEPARTMENT_ADMIN', 'Submitted after proofreading', NOW() - INTERVAL '8 days'),
    ('73000000-0000-4000-8000-000000000003', '41000000-0000-4000-8000-000000000001',
     'SLM', '72000000-0000-4000-8000-000000000001', 'SUBMITTED', 'APPROVED',
     'APPROVE', 'd48e90bd-28d4-4c21-8bb7-ba4551160c18', 'DEPARTMENT_ADMIN', 'Approved for student dispatch & download', NOW() - INTERVAL '7 days'),
    ('73000000-0000-4000-8000-000000000004', '41000000-0000-4000-8000-000000000001',
     'SLM', '72000000-0000-4000-8000-000000000003', NULL, 'DRAFT',
     'CREATE', '146a7525-cb61-4463-9680-104e99228f80', 'DEPARTMENT_ADMIN', 'Block 2 draft created', NOW() - INTERVAL '2 days'),
    ('73000000-0000-4000-8000-000000000005', '41000000-0000-4000-8000-000000000001',
     'SLM', '72000000-0000-4000-8000-000000000003', 'DRAFT', 'SUBMITTED',
     'SUBMIT', '146a7525-cb61-4463-9680-104e99228f80', 'DEPARTMENT_ADMIN', 'Awaiting independent review', NOW() - INTERVAL '1 day'),
    ('73000000-0000-4000-8000-000000000006', '41000000-0000-4000-8000-000000000001',
     'SLM', '72000000-0000-4000-8000-000000000004', 'SUBMITTED', 'RETURNED_FOR_CORRECTION',
     'RETURN_FOR_CORRECTION', 'd48e90bd-28d4-4c21-8bb7-ba4551160c18', 'DEPARTMENT_ADMIN', 'Add expected output screenshots for Exercise 4 and 6.', NOW() - INTERVAL '3 days')
ON CONFLICT (id) DO NOTHING;

-- 4. SLM Dispatches (ACKNOWLEDGED, DISPATCHED, DELIVERED)
INSERT INTO slm_dispatches (
    id, university_id, slm_id, student_id, enrolment_code,
    dispatch_mode, dispatch_status, tracking_reference, courier_name,
    dispatch_address, dispatched_at, delivered_at, acknowledged_at, remarks, created_by, updated_by
) VALUES
    ('74000000-0000-4000-8000-000000000001', '41000000-0000-4000-8000-000000000001',
     '72000000-0000-4000-8000-000000000001', '0297cb25-cd63-4daf-aad7-854471f36757', 'ASU-2026-CSE-0002',
     'COURIER', 'ACKNOWLEDGED', 'IIMT-IND-2026-8841', 'BlueDart Academic',
     'Sector 12, Ganga Nagar, Meerut, UP 250001', NOW() - INTERVAL '6 days', NOW() - INTERVAL '3 days', NOW() - INTERVAL '2 days',
     'Student confirmed physical booklet received in good condition',
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18', '0297cb25-cd63-4daf-aad7-854471f36757'),
    ('74000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001',
     '72000000-0000-4000-8000-000000000001', '0934825b-04a5-4842-a7eb-4b0b092245e5', 'ASU-2026-CSE-0003',
     'POST', 'DISPATCHED', 'SP-UP-2026-4410', 'India Post Speed Post',
     'Shastri Nagar, Meerut, UP 250004', NOW() - INTERVAL '2 days', NULL, NULL,
     'In transit to student address',
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18', 'd48e90bd-28d4-4c21-8bb7-ba4551160c18'),
    ('74000000-0000-4000-8000-000000000003', '41000000-0000-4000-8000-000000000001',
     '72000000-0000-4000-8000-000000000002', '0297cb25-cd63-4daf-aad7-854471f36757', 'ASU-2026-CSE-0002',
     'DIGITAL', 'DELIVERED', NULL, NULL,
     NULL, NOW() - INTERVAL '4 days', NOW() - INTERVAL '4 days', NULL,
     'Activated digitally via LMS Panel',
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18', 'd48e90bd-28d4-4c21-8bb7-ba4551160c18')
ON CONFLICT (id) DO NOTHING;

-- 5. E-Content & Resources + Version History
INSERT INTO lms_content (
    id, university_id, programme_structure_id, semester_id, subject_id,
    unit_number, unit_title, title, description, resource_type, external_url,
    status, version_number, published_at, published_by, created_by, updated_by
) VALUES
    ('75000000-0000-4000-8000-000000000001', '41000000-0000-4000-8000-000000000001',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000001',
     1, 'Introduction to Programming', 'Recorded Orientation & Problem-Solving Lecture',
     'Walkthrough of algorithms, flowcharts, pseudocode, and setting up your local IDE.',
     'RECORDED_LECTURE', 'https://iimtu.edu.in/',
     'PUBLISHED', 2, NOW() - INTERVAL '6 days', '146a7525-cb61-4463-9680-104e99228f80',
     '146a7525-cb61-4463-9680-104e99228f80', '146a7525-cb61-4463-9680-104e99228f80'),
    ('75000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000001',
     2, 'Control Structures & Functions', 'Branching, Loops & Modular Functions Study Note',
     'Concise summary sheet covering if/else, switch, for/while loops, and call-by-value.',
     'STUDY_NOTE', NULL,
     'PUBLISHED', 1, NOW() - INTERVAL '5 days', '146a7525-cb61-4463-9680-104e99228f80',
     '146a7525-cb61-4463-9680-104e99228f80', '146a7525-cb61-4463-9680-104e99228f80'),
    ('75000000-0000-4000-8000-000000000003', '41000000-0000-4000-8000-000000000001',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000004',
     1, 'Lab Environment & Compiler Setup', 'Programming Lab Setup Guide & Sample Code',
     'Instructions for compiling, running unit tests, and formatting lab submissions.',
     'REFERENCE_LINK', 'https://docs.oracle.com/javase/tutorial/',
     'PUBLISHED', 1, NOW() - INTERVAL '4 days', '146a7525-cb61-4463-9680-104e99228f80',
     '146a7525-cb61-4463-9680-104e99228f80', '146a7525-cb61-4463-9680-104e99228f80'),
    ('75000000-0000-4000-8000-000000000004', '41000000-0000-4000-8000-000000000001',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000001',
     3, 'Arrays & Strings', 'Unit 3 Slide Deck (Draft)',
     'Draft presentation awaiting faculty examples.',
     'PRESENTATION', NULL,
     'DRAFT', 1, NULL, NULL,
     '146a7525-cb61-4463-9680-104e99228f80', '146a7525-cb61-4463-9680-104e99228f80')
ON CONFLICT (id) DO NOTHING;

INSERT INTO lms_content_versions (
    id, university_id, content_id, version_number, title, description, external_url, change_note, created_by
) VALUES
    ('76000000-0000-4000-8000-000000000001', '41000000-0000-4000-8000-000000000001',
     '75000000-0000-4000-8000-000000000001', 1, 'Recorded Orientation Lecture',
     'Initial orientation session link.', 'https://iimtu.edu.in/', 'Initial version',
     '146a7525-cb61-4463-9680-104e99228f80'),
    ('76000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001',
     '75000000-0000-4000-8000-000000000001', 2, 'Recorded Orientation & Problem-Solving Lecture',
     'Added IDE setup walkthrough and algorithm flowchart examples.', 'https://iimtu.edu.in/', 'Updated notes and added problem-solving walkthrough',
     '146a7525-cb61-4463-9680-104e99228f80')
ON CONFLICT (id) DO NOTHING;

-- 6. Announcements (UNIVERSITY, PROGRAMME, SUBJECT)
INSERT INTO lms_announcements (
    id, university_id, scope_type, programme_structure_id, semester_id, subject_id,
    title, body, priority, pinned, status, publish_at, created_by, updated_by
) VALUES
    ('77000000-0000-4000-8000-000000000001', '41000000-0000-4000-8000-000000000001',
     'UNIVERSITY', NULL, NULL, NULL,
     'Welcome to Academic Session 2026-27 — LMS Portal Live',
     'Approved Self-Learning Material (SLM) and e-content for Semester 1 are now active. Please verify your dispatch status and submit internal assignments before the due date.',
     'IMPORTANT', TRUE, 'ACTIVE', NOW() - INTERVAL '7 days',
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18', 'd48e90bd-28d4-4c21-8bb7-ba4551160c18'),
    ('77000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001',
     'PROGRAMME', '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', NULL,
     'Internal Assignment Window Open — B.Tech CSE Semester 1',
     'Internal assignment submissions carry 30% weightage toward your Award Sheet consolidation. Formal CBT examinations will be announced separately under Examination Management.',
     'URGENT', FALSE, 'ACTIVE', NOW() - INTERVAL '3 days',
     '146a7525-cb61-4463-9680-104e99228f80', '146a7525-cb61-4463-9680-104e99228f80'),
    ('77000000-0000-4000-8000-000000000003', '41000000-0000-4000-8000-000000000001',
     'SUBJECT', '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000001',
     'CS101 Doubt Clearing Support Active',
     'Use the Academic Support tab and select Programming Fundamentals (CS101) for any unit-level clarifications.',
     'NORMAL', FALSE, 'ACTIVE', NOW() - INTERVAL '2 days',
     '146a7525-cb61-4463-9680-104e99228f80', '146a7525-cb61-4463-9680-104e99228f80')
ON CONFLICT (id) DO NOTHING;

-- 7. Prescribed Learning Activities
INSERT INTO lms_activities (
    id, university_id, programme_structure_id, semester_id, subject_id,
    title, activity_type, instructions, mandatory, due_at, status, created_by, updated_by
) VALUES
    ('78000000-0000-4000-8000-000000000001', '41000000-0000-4000-8000-000000000001',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000001',
     'Read SLM Block 1 — Chapters 1 & 2', 'READING',
     'Complete self-study of Chapters 1 and 2 and attempt all inline self-check questions before starting Assignment 1.',
     TRUE, NOW() + INTERVAL '14 days', 'PUBLISHED',
     '146a7525-cb61-4463-9680-104e99228f80', '146a7525-cb61-4463-9680-104e99228f80'),
    ('78000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000004',
     'Lab Warmup: FizzBuzz & Prime Checker', 'PRACTICE_EXERCISE',
     'Implement both programs using loops and functions, verify edge cases (0, 1, negatives), and mark complete.',
     TRUE, NOW() + INTERVAL '10 days', 'PUBLISHED',
     '146a7525-cb61-4463-9680-104e99228f80', '146a7525-cb61-4463-9680-104e99228f80'),
    ('78000000-0000-4000-8000-000000000003', '41000000-0000-4000-8000-000000000001',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000001',
     'Unit 2 Self-Assessment Quiz Reflection', 'SELF_ASSESSMENT',
     'Review your weak areas in loop invariants and trace tables and note key takeaways.',
     FALSE, NOW() + INTERVAL '21 days', 'PUBLISHED',
     '146a7525-cb61-4463-9680-104e99228f80', '146a7525-cb61-4463-9680-104e99228f80')
ON CONFLICT (id) DO NOTHING;

-- 8. Assignments / Internal Components
INSERT INTO lms_assignments (
    id, university_id, programme_structure_id, semester_id, subject_id,
    title, instructions, assignment_type, max_marks, weightage_pct,
    due_at, allow_late_submission, allow_resubmission, max_attempts,
    status, published_at, published_by, created_by, updated_by
) VALUES
    ('79000000-0000-4000-8000-000000000001', '41000000-0000-4000-8000-000000000001',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000001',
     'Internal Assignment 1 — Algorithms & Control Flow',
     'Solve all 4 flowchart/pseudocode questions and submit either typed text or a clean PDF attachment.',
     'INTERNAL_ASSIGNMENT', 20.00, 15.00,
     NOW() + INTERVAL '12 days', TRUE, TRUE, 2,
     'PUBLISHED', NOW() - INTERVAL '6 days', '146a7525-cb61-4463-9680-104e99228f80',
     '146a7525-cb61-4463-9680-104e99228f80', '146a7525-cb61-4463-9680-104e99228f80'),
    ('79000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000004',
     'Lab Record — Experiments 1 to 5',
     'Compile source code, test outputs, and short complexity observations into a single PDF.',
     'PROJECT_COMPONENT', 30.00, 15.00,
     NOW() + INTERVAL '18 days', FALSE, TRUE, 2,
     'PUBLISHED', NOW() - INTERVAL '4 days', '146a7525-cb61-4463-9680-104e99228f80',
     '146a7525-cb61-4463-9680-104e99228f80', '146a7525-cb61-4463-9680-104e99228f80'),
    ('79000000-0000-4000-8000-000000000003', '41000000-0000-4000-8000-000000000001',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000001',
     'Term Paper — Structured Programming Case Study (Draft)',
     'Draft prompt under faculty review prior to publication.',
     'TERM_PAPER', 25.00, 10.00,
     NOW() + INTERVAL '35 days', FALSE, TRUE, 2,
     'DRAFT', NULL, NULL,
     '146a7525-cb61-4463-9680-104e99228f80', '146a7525-cb61-4463-9680-104e99228f80')
ON CONFLICT (id) DO NOTHING;

-- 9. Assignment Submissions (GRADED for Award Sheet CSV + SUBMITTED awaiting review!)
INSERT INTO lms_assignment_submissions (
    id, university_id, assignment_id, student_id, enrolment_code, attempt_number,
    submission_text, late_submission, status, internal_score, feedback,
    graded_by, graded_at, submitted_at
) VALUES
    ('7a000000-0000-4000-8000-000000000001', '41000000-0000-4000-8000-000000000001',
     '79000000-0000-4000-8000-000000000001', '0297cb25-cd63-4daf-aad7-854471f36757', 'ASU-2026-CSE-0002', 1,
     'Completed all four flowchart designs with dry-run trace tables and edge-case checks for negative inputs.',
     FALSE, 'GRADED', 18.50, 'Clear logic and thorough dry-run tables. Minor formatting note on Q4.',
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18', NOW() - INTERVAL '1 day', NOW() - INTERVAL '3 days'),
    ('7a000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001',
     '79000000-0000-4000-8000-000000000001', '0934825b-04a5-4842-a7eb-4b0b092245e5', 'ASU-2026-CSE-0003', 1,
     'Submitted pseudocode solutions for Questions 1–4.',
     FALSE, 'SUBMITTED', NULL, NULL,
     NULL, NULL, NOW() - INTERVAL '18 hours'),
    ('7a000000-0000-4000-8000-000000000003', '41000000-0000-4000-8000-000000000001',
     '79000000-0000-4000-8000-000000000002', '0297cb25-cd63-4daf-aad7-854471f36757', 'ASU-2026-CSE-0002', 1,
     'Submitted lab outputs for Experiments 1–4; Experiment 5 output pending screenshot.',
     FALSE, 'RETURNED_FOR_RESUBMIT', NULL, 'Please attach Experiment 5 terminal output and resubmit.',
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18', NULL, NOW() - INTERVAL '2 days')
ON CONFLICT (id) DO NOTHING;

-- 10. Learning Progress (Student ASU-2026-CSE-0002 shows live % bars!)
INSERT INTO lms_learning_progress (
    id, university_id, student_id, programme_structure_id, semester_id, subject_id,
    item_type, item_id, reflection_note, completed_at
) VALUES
    ('7b000000-0000-4000-8000-000000000001', '41000000-0000-4000-8000-000000000001',
     '0297cb25-cd63-4daf-aad7-854471f36757', '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000001',
     'SLM', '72000000-0000-4000-8000-000000000001', 'Finished Block 1 self-study', NOW() - INTERVAL '4 days'),
    ('7b000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001',
     '0297cb25-cd63-4daf-aad7-854471f36757', '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000001',
     'CONTENT', '75000000-0000-4000-8000-000000000001', 'Watched orientation lecture', NOW() - INTERVAL '4 days'),
    ('7b000000-0000-4000-8000-000000000003', '41000000-0000-4000-8000-000000000001',
     '0297cb25-cd63-4daf-aad7-854471f36757', '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000001',
     'ASSIGNMENT', '79000000-0000-4000-8000-000000000001', 'Submitted attempt 1', NOW() - INTERVAL '3 days'),
    ('7b000000-0000-4000-8000-000000000004', '41000000-0000-4000-8000-000000000001',
     '0297cb25-cd63-4daf-aad7-854471f36757', '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000004',
     'CONTENT', '75000000-0000-4000-8000-000000000003', 'Configured IDE successfully', NOW() - INTERVAL '2 days')
ON CONFLICT (id) DO NOTHING;

-- 11. Academic Support Requests & Threaded Responses
INSERT INTO lms_support_requests (
    id, university_id, student_id, enrolment_code, programme_structure_id, semester_id, subject_id,
    category, subject_line, description, priority, status, assigned_to, resolution_summary, resolved_at, created_at
) VALUES
    ('7c000000-0000-4000-8000-000000000001', '41000000-0000-4000-8000-000000000001',
     '0297cb25-cd63-4daf-aad7-854471f36757', 'ASU-2026-CSE-0002',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000001',
     'ACADEMIC_QUERY', 'Clarification on nested loop time complexity',
     'Could you explain why two nested loops running up to N and N/2 still result in O(N^2)?',
     'NORMAL', 'IN_PROGRESS', '146a7525-cb61-4463-9680-104e99228f80', NULL, NULL, NOW() - INTERVAL '2 days'),
    ('7c000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001',
     '0934825b-04a5-4842-a7eb-4b0b092245e5', 'ASU-2026-CSE-0003',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', NULL,
     'SLM_ISSUE', 'Tracking status for printed SLM Block 1',
     'Speed Post tracking code SP-UP-2026-4410 has not updated for 24 hours. Please check dispatch.',
     'HIGH', 'OPEN', NULL, NULL, NULL, NOW() - INTERVAL '1 day'),
    ('7c000000-0000-4000-8000-000000000003', '41000000-0000-4000-8000-000000000001',
     '0297cb25-cd63-4daf-aad7-854471f36757', 'ASU-2026-CSE-0002',
     '49000000-0000-4000-8000-000000000001', '4b000000-0000-4000-8000-000000000001', '4c000000-0000-4000-8000-000000000004',
     'ASSIGNMENT_HELP', 'PDF format confirmation for Lab Record',
     'Is a single combined PDF preferred for Experiments 1–5?',
     'NORMAL', 'RESOLVED', '146a7525-cb61-4463-9680-104e99228f80',
     'Confirmed: combine all experiments into one indexed PDF under 25 MB.', NOW() - INTERVAL '12 hours', NOW() - INTERVAL '3 days')
ON CONFLICT (id) DO NOTHING;

INSERT INTO lms_support_responses (
    id, university_id, request_id, author_id, author_role, message, created_at
) VALUES
    ('7d000000-0000-4000-8000-000000000001', '41000000-0000-4000-8000-000000000001',
     '7c000000-0000-4000-8000-000000000001', '146a7525-cb61-4463-9680-104e99228f80', 'DEPARTMENT_ADMIN',
     'Total iterations are N * (N/2) = 0.5 * N^2. Big-O drops constant factors like 0.5, so asymptotic growth remains O(N^2). Let us know if you want a worked table!', NOW() - INTERVAL '1 day'),
    ('7d000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001',
     '7c000000-0000-4000-8000-000000000003', '146a7525-cb61-4463-9680-104e99228f80', 'DEPARTMENT_ADMIN',
     'Yes, please submit one combined PDF containing code listings and terminal output screenshots.', NOW() - INTERVAL '12 hours')
ON CONFLICT (id) DO NOTHING;

-- 12. In-App Notifications (for both active Dept Admin and Student!)
INSERT INTO lms_notifications (
    id, university_id, recipient_user_id, event_type, title, message, reference_type, reference_id, read_flag, created_at
) VALUES
    ('7e000000-0000-4000-8000-000000000001', '41000000-0000-4000-8000-000000000001',
     '1ded1d2c-c438-496c-83f7-6877bcdefe7e', 'SLM_SUBMITTED',
     'SLM Awaiting Review: SLM-CS101-V2',
     'Block 2: Arrays & Pointers has been submitted by Department Admin for independent review.',
     'SLM', '72000000-0000-4000-8000-000000000003', FALSE, NOW() - INTERVAL '1 day'),
    ('7e000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001',
     '1ded1d2c-c438-496c-83f7-6877bcdefe7e', 'ASSIGNMENT_SUBMITTED',
     'New Assignment Submission (ASU-2026-CSE-0003)',
     'Internal Assignment 1 submission is awaiting review and grading.',
     'LMS_SUBMISSION', '7a000000-0000-4000-8000-000000000002', FALSE, NOW() - INTERVAL '18 hours'),
    ('7e000000-0000-4000-8000-000000000003', '41000000-0000-4000-8000-000000000001',
     '0297cb25-cd63-4daf-aad7-854471f36757', 'ASSIGNMENT_GRADED',
     'Assignment 1 Graded: 18.5 / 20',
     'Your submission for Internal Assignment 1 has been graded. View feedback in LMS Panel.',
     'LMS_SUBMISSION', '7a000000-0000-4000-8000-000000000001', FALSE, NOW() - INTERVAL '1 day')
ON CONFLICT (id) DO NOTHING;

-- 13. Append-Only Audit Events
INSERT INTO lms_audit_events (
    id, university_id, correlation_id, actor_id, actor_role, action, entity_type, entity_id, details, occurred_at
) VALUES
    ('7f000000-0000-4000-8000-000000000001', '41000000-0000-4000-8000-000000000001',
     'seed-corr-001', 'd48e90bd-28d4-4c21-8bb7-ba4551160c18', 'DEPARTMENT_ADMIN',
     'LMS_ACCESS_ACTIVATED', 'LMS_STUDENT_ACCESS', '71000000-0000-4000-8000-000000000001', 'Enrolment ASU-2026-CSE-0002', NOW() - INTERVAL '10 days'),
    ('7f000000-0000-4000-8000-000000000002', '41000000-0000-4000-8000-000000000001',
     'seed-corr-002', 'd48e90bd-28d4-4c21-8bb7-ba4551160c18', 'DEPARTMENT_ADMIN',
     'SLM_APPROVED', 'SLM', '72000000-0000-4000-8000-000000000001', 'SLM-CS101-V1 approved independently', NOW() - INTERVAL '7 days'),
    ('7f000000-0000-4000-8000-000000000003', '41000000-0000-4000-8000-000000000001',
     'seed-corr-003', 'd48e90bd-28d4-4c21-8bb7-ba4551160c18', 'DEPARTMENT_ADMIN',
     'SLM_DISPATCHED', 'SLM_DISPATCH', '74000000-0000-4000-8000-000000000001', 'SLM-CS101-V1 -> ASU-2026-CSE-0002 (COURIER)', NOW() - INTERVAL '6 days'),
    ('7f000000-0000-4000-8000-000000000004', '41000000-0000-4000-8000-000000000001',
     'seed-corr-004', 'd48e90bd-28d4-4c21-8bb7-ba4551160c18', 'DEPARTMENT_ADMIN',
     'SUBMISSION_GRADED', 'LMS_SUBMISSION', '7a000000-0000-4000-8000-000000000001', 'Score: 18.50', NOW() - INTERVAL '1 day')
ON CONFLICT (id) DO NOTHING;

-- =========================================================================
-- UNIVERSITY 2 (HGU): 41000000-0000-4000-8000-000000000002
-- Seeded separately to verify multi-tenant isolation!
-- =========================================================================
INSERT INTO lms_student_access (
    id, university_id, student_id, enrolment_id, enrolment_code,
    programme_structure_id, semester_id, access_status, activated_by, activated_at, created_by, updated_by
) VALUES
    ('81000000-0000-4000-8000-000000000001', '41000000-0000-4000-8000-000000000002',
     '60000000-0000-4000-8000-000000000018', '59000000-0000-4000-8000-000000000002', 'HGU-2026-MCA-0001',
     '49000000-0000-4000-8000-000000000002', '4b000000-0000-4000-8000-000000000005',
     'ACTIVE', 'd48e90bd-28d4-4c21-8bb7-ba4551160c18', NOW() - INTERVAL '5 days',
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18', 'd48e90bd-28d4-4c21-8bb7-ba4551160c18')
ON CONFLICT (id) DO NOTHING;

INSERT INTO slm_materials (
    id, university_id, programme_structure_id, semester_id, subject_id,
    slm_code, title, description, material_format, edition_label,
    approval_status, review_remarks,
    created_by, submitted_by, submitted_at, reviewed_by, approved_by, approved_at, updated_by
) VALUES
    ('82000000-0000-4000-8000-000000000001', '41000000-0000-4000-8000-000000000002',
     '49000000-0000-4000-8000-000000000002', '4b000000-0000-4000-8000-000000000005', '4c000000-0000-4000-8000-000000000006',
     'HGU-IT501-V1', 'Cloud Architecture — Self-Learning Module 1',
     'Tenant-isolated sample SLM for HGU MCA Semester 1 (must NOT appear in University 1).',
     'DIGITAL', '1.0', 'APPROVED', 'Approved for HGU MCA students only.',
     '146a7525-cb61-4463-9680-104e99228f80', '146a7525-cb61-4463-9680-104e99228f80', NOW() - INTERVAL '4 days',
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18', 'd48e90bd-28d4-4c21-8bb7-ba4551160c18', NOW() - INTERVAL '3 days',
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18')
ON CONFLICT (id) DO NOTHING;

INSERT INTO lms_announcements (
    id, university_id, scope_type, title, body, priority, pinned, status, publish_at, created_by, updated_by
) VALUES
    ('87000000-0000-4000-8000-000000000001', '41000000-0000-4000-8000-000000000002',
     'UNIVERSITY', 'HGU MCA Orientation — Tenant Isolation Check',
     'This announcement belongs strictly to HGU (41000000-...-0002) and must never appear inside ASU.',
     'NORMAL', TRUE, 'ACTIVE', NOW() - INTERVAL '2 days',
     'd48e90bd-28d4-4c21-8bb7-ba4551160c18', 'd48e90bd-28d4-4c21-8bb7-ba4551160c18')
ON CONFLICT (id) DO NOTHING;
