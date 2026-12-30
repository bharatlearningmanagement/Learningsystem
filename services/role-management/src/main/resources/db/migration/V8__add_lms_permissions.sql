-- =========================================================================
-- V8: Learning Management Service (LMS) Permissions & Role Mappings
-- Idempotent, non-destructive. Keeps all permission ownership in role-management.
-- Columns verified against V2__create_role_management_tables.sql.
-- =========================================================================

SET search_path TO role_management;

INSERT INTO tenant_permissions (code, name, category, scope_level, description, is_sensitive) VALUES
    ('LMS_DASHBOARD_VIEW',    'View LMS Dashboard',         'LMS', 'UNIVERSITY',  'View LMS Panel overview and dashboard metrics', FALSE),
    ('LMS_SLM_VIEW',          'View Study Material (SLM)',  'LMS', 'UNIVERSITY',  'View Self-Learning Material (SLM) catalogue and approved resources', FALSE),
    ('LMS_SLM_MANAGE',        'Manage Study Material',      'LMS', 'DEPARTMENT',  'Create, upload, and submit Self-Learning Material drafts', FALSE),
    ('LMS_SLM_APPROVE',       'Approve Study Material',     'LMS', 'DEPARTMENT',  'Review and approve or return Self-Learning Material', TRUE),
    ('LMS_SLM_DISPATCH',      'Dispatch Study Material',    'LMS', 'DEPARTMENT',  'Create and track SLM dispatch records to enrolled students', FALSE),
    ('LMS_CONTENT_VIEW',      'View E-Content',             'LMS', 'UNIVERSITY',  'View published e-content and learning resources', FALSE),
    ('LMS_CONTENT_MANAGE',    'Manage E-Content',           'LMS', 'DEPARTMENT',  'Create, upload, version, publish, and withdraw e-content', FALSE),
    ('LMS_ACTIVITY_MANAGE',   'Manage Learning Activities', 'LMS', 'DEPARTMENT',  'Create and manage prescribed learning activities and announcements', FALSE),
    ('LMS_ASSIGNMENT_MANAGE', 'Manage Assignments',         'LMS', 'DEPARTMENT',  'Create and publish LMS assignments and internal components', FALSE),
    ('LMS_ASSIGNMENT_SUBMIT', 'Submit Assignments',         'LMS', 'UNIVERSITY',  'Submit assignment responses and attachments as an enrolled student', FALSE),
    ('LMS_ASSIGNMENT_REVIEW', 'Review & Grade Assignments', 'LMS', 'DEPARTMENT',  'Review, provide feedback, and grade LMS internal assignment submissions', TRUE),
    ('LMS_SUPPORT_CREATE',    'Create Support Query',       'LMS', 'UNIVERSITY',  'Raise academic support queries for enrolled subjects', FALSE),
    ('LMS_SUPPORT_MANAGE',    'Manage Support Queries',     'LMS', 'DEPARTMENT',  'Respond to, assign, and resolve student academic support queries', FALSE),
    ('LMS_REPORT_VIEW',       'View LMS Reports',           'LMS', 'UNIVERSITY',  'View LMS reports, engagement summaries, and internal component exports', FALSE)
ON CONFLICT (code) DO NOTHING;

-- Platform / Super Admins
INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code IN ('PLATFORM_SUPER_ADMIN', 'SUPER_ADMIN') AND r.university_id IS NULL
  AND p.code IN (
      'LMS_DASHBOARD_VIEW', 'LMS_SLM_VIEW', 'LMS_SLM_MANAGE', 'LMS_SLM_APPROVE', 'LMS_SLM_DISPATCH',
      'LMS_CONTENT_VIEW', 'LMS_CONTENT_MANAGE', 'LMS_ACTIVITY_MANAGE',
      'LMS_ASSIGNMENT_MANAGE', 'LMS_ASSIGNMENT_REVIEW', 'LMS_SUPPORT_MANAGE', 'LMS_REPORT_VIEW'
  )
ON CONFLICT DO NOTHING;

-- Multi-University Admin (oversight & reporting)
INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code = 'MULTI_UNIVERSITY_ADMIN' AND r.university_id IS NULL
  AND p.code IN ('LMS_DASHBOARD_VIEW', 'LMS_SLM_VIEW', 'LMS_CONTENT_VIEW', 'LMS_REPORT_VIEW')
ON CONFLICT DO NOTHING;

-- University Admin / Legacy Admin
INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code IN ('UNIVERSITY_ADMIN', 'ADMIN') AND r.university_id IS NULL
  AND p.code IN (
      'LMS_DASHBOARD_VIEW', 'LMS_SLM_VIEW', 'LMS_SLM_MANAGE', 'LMS_SLM_APPROVE', 'LMS_SLM_DISPATCH',
      'LMS_CONTENT_VIEW', 'LMS_CONTENT_MANAGE', 'LMS_ACTIVITY_MANAGE',
      'LMS_ASSIGNMENT_MANAGE', 'LMS_ASSIGNMENT_REVIEW', 'LMS_SUPPORT_MANAGE', 'LMS_REPORT_VIEW'
  )
ON CONFLICT DO NOTHING;

-- Department Admin / Department
INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code IN ('DEPARTMENT_ADMIN', 'DEPARTMENT') AND r.university_id IS NULL
  AND p.code IN (
      'LMS_DASHBOARD_VIEW', 'LMS_SLM_VIEW', 'LMS_SLM_MANAGE', 'LMS_SLM_APPROVE', 'LMS_SLM_DISPATCH',
      'LMS_CONTENT_VIEW', 'LMS_CONTENT_MANAGE', 'LMS_ACTIVITY_MANAGE',
      'LMS_ASSIGNMENT_MANAGE', 'LMS_ASSIGNMENT_REVIEW', 'LMS_SUPPORT_MANAGE', 'LMS_REPORT_VIEW'
  )
ON CONFLICT DO NOTHING;

-- Faculty (authoring, grading, support; no self-approval)
INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code = 'FACULTY' AND r.university_id IS NULL
  AND p.code IN (
      'LMS_DASHBOARD_VIEW', 'LMS_SLM_VIEW', 'LMS_SLM_MANAGE',
      'LMS_CONTENT_VIEW', 'LMS_CONTENT_MANAGE', 'LMS_ACTIVITY_MANAGE',
      'LMS_ASSIGNMENT_MANAGE', 'LMS_ASSIGNMENT_REVIEW', 'LMS_SUPPORT_MANAGE', 'LMS_REPORT_VIEW'
  )
ON CONFLICT DO NOTHING;

-- Exam Controller (read-only internal component evidence & reports)
INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code = 'EXAM_CONTROLLER' AND r.university_id IS NULL
  AND p.code IN ('LMS_DASHBOARD_VIEW', 'LMS_SLM_VIEW', 'LMS_CONTENT_VIEW', 'LMS_REPORT_VIEW')
ON CONFLICT DO NOTHING;

-- Examiner / Evaluator (review internal assignments & read internal reports)
INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code IN ('EXAMINER', 'EVALUATOR') AND r.university_id IS NULL
  AND p.code IN ('LMS_DASHBOARD_VIEW', 'LMS_ASSIGNMENT_REVIEW', 'LMS_REPORT_VIEW')
ON CONFLICT DO NOTHING;

-- Student / Candidate (enrolled access only)
INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code IN ('STUDENT', 'CANDIDATE') AND r.university_id IS NULL
  AND p.code IN (
      'LMS_DASHBOARD_VIEW', 'LMS_SLM_VIEW', 'LMS_CONTENT_VIEW',
      'LMS_ASSIGNMENT_SUBMIT', 'LMS_SUPPORT_CREATE'
  )
ON CONFLICT DO NOTHING;
