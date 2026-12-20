-- Optional local-only demo data for student1@test.com.
-- candidate_id is the user's Auth Service UUID (JWT sub claim).

BEGIN;
SET LOCAL search_path TO exam_management;

INSERT INTO exam_categories (id, category_code, category_name, description)
VALUES (
    '30000000-0000-4000-8000-000000000001',
    'STUDENT-DEMO',
    'Student Demo Examinations',
    'Local demonstration examinations for the candidate dashboard'
)
ON CONFLICT (category_code) DO NOTHING;

INSERT INTO examinations (
    id, organisation_id, exam_code, exam_name, description, category_id,
    exam_type, exam_mode, duration_minutes, passing_marks,
    instructions, created_by
)
SELECT demo.id, '30000000-0000-4000-8000-000000000002', demo.exam_code, demo.exam_name,
       demo.description, category.id, 'OBJECTIVE', 'ONLINE', 60, 35,
       '<p>Read each question carefully. This is demonstration data.</p>',
       '30000000-0000-4000-8000-000000000003'
FROM (VALUES
    ('30000000-0000-4000-8000-000000000011'::UUID, 'DEMO-UPCOMING-01',
     'Java Fundamentals - Upcoming', 'A scheduled Java fundamentals assessment.'),
    ('30000000-0000-4000-8000-000000000012'::UUID, 'DEMO-LIVE-01',
     'SQL Essentials - In Progress', 'A currently open SQL assessment.'),
    ('30000000-0000-4000-8000-000000000013'::UUID, 'DEMO-PAST-01',
     'Web Basics - Past Schedule', 'An assessment with a past schedule.'),
    ('30000000-0000-4000-8000-000000000014'::UUID, 'DEMO-PENDING-01',
     'Programming Logic - Schedule Pending', 'An assigned assessment awaiting its schedule.')
) AS demo(id, exam_code, exam_name, description)
CROSS JOIN exam_categories category
WHERE category.id = '30000000-0000-4000-8000-000000000001'
ON CONFLICT (id) DO NOTHING;

INSERT INTO exam_settings (exam_id)
SELECT id
FROM examinations
WHERE id IN (
    '30000000-0000-4000-8000-000000000011',
    '30000000-0000-4000-8000-000000000012',
    '30000000-0000-4000-8000-000000000013',
    '30000000-0000-4000-8000-000000000014'
)
ON CONFLICT (exam_id) DO NOTHING;

INSERT INTO exam_sections (id, exam_id, section_name, sequence_no)
VALUES
    ('30000000-0000-4000-8000-000000000021', '30000000-0000-4000-8000-000000000011', 'Core Concepts', 1),
    ('30000000-0000-4000-8000-000000000022', '30000000-0000-4000-8000-000000000012', 'Core Concepts', 1),
    ('30000000-0000-4000-8000-000000000023', '30000000-0000-4000-8000-000000000013', 'Core Concepts', 1),
    ('30000000-0000-4000-8000-000000000024', '30000000-0000-4000-8000-000000000014', 'Core Concepts', 1)
ON CONFLICT (id) DO NOTHING;

INSERT INTO exam_paper_snapshots (
    id, exam_id, version_no, content_hash, status, created_by, published_at
)
VALUES
    ('30000000-0000-4000-8000-000000000031', '30000000-0000-4000-8000-000000000011', 1, 'student-demo-upcoming-v1', 'DRAFT', '30000000-0000-4000-8000-000000000003', NULL),
    ('30000000-0000-4000-8000-000000000032', '30000000-0000-4000-8000-000000000012', 1, 'student-demo-live-v1', 'DRAFT', '30000000-0000-4000-8000-000000000003', NULL),
    ('30000000-0000-4000-8000-000000000033', '30000000-0000-4000-8000-000000000013', 1, 'student-demo-past-v1', 'DRAFT', '30000000-0000-4000-8000-000000000003', NULL),
    ('30000000-0000-4000-8000-000000000034', '30000000-0000-4000-8000-000000000014', 1, 'student-demo-pending-v1', 'DRAFT', '30000000-0000-4000-8000-000000000003', NULL)
ON CONFLICT (id) DO NOTHING;

UPDATE exam_paper_snapshots
SET status = 'PUBLISHED', published_at = CURRENT_TIMESTAMP
WHERE id IN (
    '30000000-0000-4000-8000-000000000031',
    '30000000-0000-4000-8000-000000000032',
    '30000000-0000-4000-8000-000000000033',
    '30000000-0000-4000-8000-000000000034'
)
AND status = 'DRAFT';

DO $$
BEGIN
    IF EXISTS (
        SELECT 1
        FROM information_schema.columns
        WHERE table_schema = current_schema()
          AND table_name = 'examinations'
          AND column_name = 'published_paper_snapshot_id'
    ) THEN
        EXECUTE $sql$
            UPDATE examinations
            SET status = 'PUBLISHED',
                approved_by = '30000000-0000-4000-8000-000000000003',
                published_by = '30000000-0000-4000-8000-000000000003',
                published_at = CURRENT_TIMESTAMP,
                published_paper_snapshot_id = CASE id
                    WHEN '30000000-0000-4000-8000-000000000011' THEN '30000000-0000-4000-8000-000000000031'::UUID
                    WHEN '30000000-0000-4000-8000-000000000012' THEN '30000000-0000-4000-8000-000000000032'::UUID
                    WHEN '30000000-0000-4000-8000-000000000013' THEN '30000000-0000-4000-8000-000000000033'::UUID
                    WHEN '30000000-0000-4000-8000-000000000014' THEN '30000000-0000-4000-8000-000000000034'::UUID
                END
            WHERE id IN (
                '30000000-0000-4000-8000-000000000011',
                '30000000-0000-4000-8000-000000000012',
                '30000000-0000-4000-8000-000000000013',
                '30000000-0000-4000-8000-000000000014'
            )
            AND status <> 'PUBLISHED'
        $sql$;
    ELSE
        UPDATE examinations
        SET status = 'PUBLISHED',
            approved_by = '30000000-0000-4000-8000-000000000003',
            published_by = '30000000-0000-4000-8000-000000000003',
            published_at = CURRENT_TIMESTAMP
        WHERE id IN (
            '30000000-0000-4000-8000-000000000011',
            '30000000-0000-4000-8000-000000000012',
            '30000000-0000-4000-8000-000000000013',
            '30000000-0000-4000-8000-000000000014'
        )
        AND status <> 'PUBLISHED';
    END IF;
END
$$;

INSERT INTO exam_schedules (id, exam_id, start_time, end_time, time_zone, late_entry_allowed)
VALUES
    ('30000000-0000-4000-8000-000000000061', '30000000-0000-4000-8000-000000000011', CURRENT_TIMESTAMP + INTERVAL '1 day', CURRENT_TIMESTAMP + INTERVAL '1 day 1 hour', 'UTC', TRUE),
    ('30000000-0000-4000-8000-000000000062', '30000000-0000-4000-8000-000000000012', CURRENT_TIMESTAMP - INTERVAL '30 minutes', CURRENT_TIMESTAMP + INTERVAL '30 minutes', 'UTC', TRUE),
    ('30000000-0000-4000-8000-000000000063', '30000000-0000-4000-8000-000000000013', CURRENT_TIMESTAMP - INTERVAL '3 days', CURRENT_TIMESTAMP - INTERVAL '2 days 23 hours', 'UTC', FALSE)
ON CONFLICT (id) DO UPDATE
SET start_time = EXCLUDED.start_time,
    end_time = EXCLUDED.end_time,
    time_zone = EXCLUDED.time_zone,
    late_entry_allowed = EXCLUDED.late_entry_allowed;

WITH new_assignments AS (
    INSERT INTO exam_assignments (exam_id, candidate_id, max_attempts, assigned_by)
    SELECT demo.exam_id, 'f1c6b08b-1580-498f-be98-3a5332578610'::UUID, 2,
           '30000000-0000-4000-8000-000000000003'
    FROM (VALUES
        ('30000000-0000-4000-8000-000000000011'::UUID),
        ('30000000-0000-4000-8000-000000000012'::UUID),
        ('30000000-0000-4000-8000-000000000013'::UUID),
        ('30000000-0000-4000-8000-000000000014'::UUID)
    ) AS demo(exam_id)
    ON CONFLICT (exam_id, candidate_id) WHERE assignment_status = 'ASSIGNED' DO NOTHING
    RETURNING id
)
INSERT INTO exam_assignment_history (assignment_id, new_status, changed_by, reason)
SELECT id, 'ASSIGNED', '30000000-0000-4000-8000-000000000003',
       'Local student dashboard demonstration data'
FROM new_assignments;

INSERT INTO exam_status_history (exam_id, new_status, changed_by, reason)
SELECT id, 'PUBLISHED', '30000000-0000-4000-8000-000000000003',
       'Local student dashboard demonstration data'
FROM examinations demo
WHERE demo.id IN (
    '30000000-0000-4000-8000-000000000011',
    '30000000-0000-4000-8000-000000000012',
    '30000000-0000-4000-8000-000000000013',
    '30000000-0000-4000-8000-000000000014'
)
AND NOT EXISTS (
    SELECT 1
    FROM exam_status_history history
    WHERE history.exam_id = demo.id
      AND history.new_status = 'PUBLISHED'
      AND history.reason = 'Local student dashboard demonstration data'
);

COMMIT;
