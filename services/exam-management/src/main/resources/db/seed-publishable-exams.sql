-- ============================================================================
-- SEED PUBLISHABLE EXAM PREREQUISITES (IDEMPOTENT)
-- Completes exam_settings, exam_sections, exam_schedules, exam_paper_snapshots,
-- and exam_paper_items for the 3 seeded exams so POST /exams/{id}/publish passes.
-- ============================================================================

SET search_path TO exam_management;

-- 1. Exam Settings
INSERT INTO exam_settings (
    exam_id, shuffle_questions, shuffle_options, negative_marking,
    allow_back_navigation, allow_mark_for_review, auto_submit, max_attempts,
    webcam_required, screen_sharing_required, tab_change_monitoring,
    result_visibility, late_entry_policy, late_entry_grace_minutes, session_recovery_policy
) VALUES
    ('53000000-0000-4000-8000-000000000001', TRUE, TRUE, FALSE, TRUE, TRUE, TRUE, 1, TRUE,  TRUE,  TRUE,  'AFTER_PUBLICATION', 'DENY', 0, 'RESUME'),
    ('53000000-0000-4000-8000-000000000002', FALSE, FALSE, FALSE, TRUE, TRUE, TRUE, 1, TRUE, TRUE,  TRUE,  'AFTER_PUBLICATION', 'DENY', 0, 'RESUME'),
    ('53000000-0000-4000-8000-000000000003', TRUE, TRUE, FALSE, TRUE, TRUE, TRUE, 1, FALSE, FALSE, TRUE,  'AFTER_PUBLICATION', 'DENY', 0, 'RESUME')
ON CONFLICT (exam_id) DO NOTHING;

-- 2. Exam Sections
INSERT INTO exam_sections (id, exam_id, section_name, description, sequence_no, duration_minutes, negative_marking) VALUES
    ('5b000000-0000-4000-8000-000000000001', '53000000-0000-4000-8000-000000000001', 'Section A — Core Theory', 'Compulsory objective questions', 1, 120, FALSE),
    ('5b000000-0000-4000-8000-000000000002', '53000000-0000-4000-8000-000000000002', 'Section A — Practical',   'Compulsory practical assessment', 1, 90,  FALSE),
    ('5b000000-0000-4000-8000-000000000003', '53000000-0000-4000-8000-000000000003', 'Section A — Cloud Core',  'Compulsory mid-semester items',   1, 90,  FALSE)
ON CONFLICT (id) DO NOTHING;

-- 3. Upcoming / Active Schedules (end_time in the future so publish check passes)
INSERT INTO exam_schedules (id, exam_id, start_time, end_time, time_zone, late_entry_allowed, status) VALUES
    ('5c000000-0000-4000-8000-000000000001', '53000000-0000-4000-8000-000000000001', CURRENT_TIMESTAMP + INTERVAL '1 day',  CURRENT_TIMESTAMP + INTERVAL '14 days', 'Asia/Kolkata', FALSE, 'SCHEDULED'),
    ('5c000000-0000-4000-8000-000000000002', '53000000-0000-4000-8000-000000000002', CURRENT_TIMESTAMP - INTERVAL '1 hour', CURRENT_TIMESTAMP + INTERVAL '14 days', 'Asia/Kolkata', FALSE, 'SCHEDULED'),
    ('5c000000-0000-4000-8000-000000000003', '53000000-0000-4000-8000-000000000003', CURRENT_TIMESTAMP + INTERVAL '2 days', CURRENT_TIMESTAMP + INTERVAL '14 days', 'Asia/Kolkata', FALSE, 'SCHEDULED')
ON CONFLICT (id) DO NOTHING;

-- 4. Draft Question Paper Snapshots (content_hash uses valid 64-char placeholder; recomputed on publish)
INSERT INTO exam_paper_snapshots (id, exam_id, version_no, content_hash, selection_criteria, status, created_by) VALUES
    ('5d000000-0000-4000-8000-000000000001', '53000000-0000-4000-8000-000000000001', 1, repeat('a', 64), '{}'::jsonb, 'DRAFT', '30000000-0000-4000-8000-000000000001'),
    ('5d000000-0000-4000-8000-000000000002', '53000000-0000-4000-8000-000000000002', 1, repeat('b', 64), '{}'::jsonb, 'DRAFT', '30000000-0000-4000-8000-000000000001'),
    ('5d000000-0000-4000-8000-000000000003', '53000000-0000-4000-8000-000000000003', 1, repeat('c', 64), '{}'::jsonb, 'DRAFT', '30000000-0000-4000-8000-000000000001')
ON CONFLICT (id) DO NOTHING;

-- 5. Paper Items referencing existing PUBLISHED question_bank_versions (totals match exam maximum_marks & >= passing_marks)
INSERT INTO exam_paper_items (id, snapshot_id, exam_id, section_id, question_version_id, question_sequence, difficulty, question_type, marks, negative_marks) VALUES
    -- ASU-CS101-2026 (total = 100, passing = 40)
    ('5e000000-0000-4000-8000-000000000001', '5d000000-0000-4000-8000-000000000001', '53000000-0000-4000-8000-000000000001', '5b000000-0000-4000-8000-000000000001', '149b9c72-13ed-45f6-a7d6-0d85dd853827', 1, 'MEDIUM', 'MULTIPLE_CHOICE', 50.00, 0),
    ('5e000000-0000-4000-8000-000000000002', '5d000000-0000-4000-8000-000000000001', '53000000-0000-4000-8000-000000000001', '5b000000-0000-4000-8000-000000000001', '524d8d45-75e7-46a0-b60c-9d95b1849e6c', 2, 'MEDIUM', 'SINGLE_CHOICE',   50.00, 0),
    -- ASU-CS104-2026 (total = 50, passing = 20)
    ('5e000000-0000-4000-8000-000000000003', '5d000000-0000-4000-8000-000000000002', '53000000-0000-4000-8000-000000000002', '5b000000-0000-4000-8000-000000000002', 'f3ad6a1d-6ca5-44d7-ba68-2d6cb0ba25af', 1, 'MEDIUM', 'MULTIPLE_CHOICE', 25.00, 0),
    ('5e000000-0000-4000-8000-000000000004', '5d000000-0000-4000-8000-000000000002', '53000000-0000-4000-8000-000000000002', '5b000000-0000-4000-8000-000000000002', '524d8d45-75e7-46a0-b60c-9d95b1849e6c', 2, 'MEDIUM', 'SINGLE_CHOICE',   25.00, 0),
    -- HGU-IT501-2026 (total = 100, passing = 40)
    ('5e000000-0000-4000-8000-000000000005', '5d000000-0000-4000-8000-000000000003', '53000000-0000-4000-8000-000000000003', '5b000000-0000-4000-8000-000000000003', '837fd6db-ffe1-4574-ab13-de0f10bc7b12', 1, 'MEDIUM', 'MULTIPLE_CHOICE', 50.00, 0),
    ('5e000000-0000-4000-8000-000000000006', '5d000000-0000-4000-8000-000000000003', '53000000-0000-4000-8000-000000000003', '5b000000-0000-4000-8000-000000000003', '69a53bbf-50af-4750-bea6-837d9777be7d', 2, 'MEDIUM', 'MULTIPLE_CHOICE', 50.00, 0)
ON CONFLICT (id) DO NOTHING;

-- Verification summary
SELECT e.exam_code, e.status,
       (SELECT COUNT(*) FROM exam_settings s WHERE s.exam_id = e.id) AS settings,
       (SELECT COUNT(*) FROM exam_sections sec WHERE sec.exam_id = e.id) AS sections,
       (SELECT COUNT(*) FROM exam_schedules sch WHERE sch.exam_id = e.id AND sch.status = 'SCHEDULED' AND sch.end_time > CURRENT_TIMESTAMP) AS schedules,
       (SELECT COUNT(*) FROM exam_paper_snapshots snap WHERE snap.exam_id = e.id AND snap.status = 'DRAFT') AS draft_papers,
       (SELECT COALESCE(SUM(i.marks), 0) FROM exam_paper_items i WHERE i.exam_id = e.id) AS paper_marks,
       e.passing_marks
FROM examinations e
WHERE e.id IN (
    '53000000-0000-4000-8000-000000000001',
    '53000000-0000-4000-8000-000000000002',
    '53000000-0000-4000-8000-000000000003'
)
ORDER BY e.exam_code;
