-- Optional local-development seed data. This file is intentionally not run by Flyway.
INSERT INTO exam_categories (category_code, category_name, description)
VALUES ('TECH', 'Technical Examination', 'Technical skill assessment')
ON CONFLICT (category_code) DO NOTHING;

INSERT INTO examinations (
    organisation_id,
    exam_code,
    exam_name,
    category_id,
    exam_type,
    exam_mode,
    duration_minutes,
    passing_marks,
    passing_percentage,
    instructions,
    created_by
)
SELECT
    '11111111-1111-4111-8111-111111111111'::UUID,
    'JAVA-2026-001',
    'Java Developer Assessment',
    category.id,
    'OBJECTIVE',
    'ONLINE',
    90,
    40,
    40,
    '<p>Read all questions carefully.</p>',
    '22222222-2222-4222-8222-222222222222'::UUID
FROM exam_categories category
WHERE category.category_code = 'TECH'
ON CONFLICT (organisation_id, exam_code) WHERE deleted_at IS NULL DO NOTHING;
