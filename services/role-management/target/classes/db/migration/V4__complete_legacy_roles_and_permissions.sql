-- =========================================================================
-- V4: Complete legacy role definitions & missing MULTI_UNIVERSITY_ADMIN
-- permission mappings (idempotent, non-destructive).
-- =========================================================================

SET search_path TO role_management;

-- Ensure MULTI_UNIVERSITY_ADMIN has its full V30 permission set
INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code = 'MULTI_UNIVERSITY_ADMIN' AND r.university_id IS NULL
  AND p.code IN (
      'UNIVERSITY_VIEW', 'UNIVERSITY_MANAGE', 'USER_CREATE', 'USER_UPDATE',
      'DEPARTMENT_CREATE', 'DEPARTMENT_UPDATE', 'STUDENT_CREATE', 'STUDENT_UPDATE', 'STUDENT_VERIFY',
      'EXAM_CREATE', 'EXAM_UPDATE', 'EXAM_APPROVE', 'REPORT_VIEW', 'REPORT_EXPORT'
  )
ON CONFLICT DO NOTHING;

-- Ensure legacy JWT/system role codes also exist in tenant_roles
INSERT INTO tenant_roles (code, name, description, scope_level, university_id, is_system_role) VALUES
    ('SUPER_ADMIN', 'Super Admin (Legacy)', 'Legacy platform super administrator role', 'PLATFORM', NULL, TRUE),
    ('ADMIN', 'Administrator (Legacy)', 'Legacy university administrator role', 'UNIVERSITY', NULL, TRUE),
    ('DEPARTMENT', 'Department (Legacy)', 'Legacy department administrator role', 'DEPARTMENT', NULL, TRUE),
    ('EVALUATOR', 'Evaluator', 'Evaluates examination scripts and descriptive answers', 'EXAMINATION', NULL, TRUE),
    ('INVIGILATOR', 'Invigilator', 'Monitors live examinations and handles alerts', 'EXAMINATION', NULL, TRUE),
    ('CANDIDATE', 'Candidate (Legacy)', 'Legacy student candidate role', 'EXAMINATION', NULL, TRUE)
ON CONFLICT DO NOTHING;

-- Map legacy roles to matching core permissions
INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code = 'SUPER_ADMIN' AND r.university_id IS NULL
  AND p.code IN (
      'PLATFORM_MANAGE', 'TENANT_CREATE', 'TENANT_UPDATE', 'TENANT_SUSPEND',
      'UNIVERSITY_VIEW', 'USER_CREATE', 'USER_UPDATE', 'USER_DISABLE',
      'ROLE_ASSIGN', 'ROLE_REVOKE', 'REPORT_VIEW', 'REPORT_EXPORT'
  )
ON CONFLICT DO NOTHING;

INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code = 'ADMIN' AND r.university_id IS NULL
  AND p.code IN (
      'UNIVERSITY_VIEW', 'UNIVERSITY_MANAGE', 'USER_CREATE', 'USER_UPDATE', 'USER_DISABLE',
      'ROLE_CREATE', 'ROLE_ASSIGN', 'ROLE_REVOKE',
      'DEPARTMENT_CREATE', 'DEPARTMENT_UPDATE',
      'STUDENT_CREATE', 'STUDENT_UPDATE', 'STUDENT_VERIFY',
      'EXAM_CREATE', 'EXAM_UPDATE', 'EXAM_APPROVE', 'EXAM_PUBLISH',
      'QUESTION_CREATE', 'QUESTION_APPROVE',
      'PROCTOR_ASSIGN', 'MONITORING_VIEW', 'INCIDENT_REVIEW',
      'REPORT_VIEW', 'REPORT_EXPORT'
  )
ON CONFLICT DO NOTHING;

INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code = 'DEPARTMENT' AND r.university_id IS NULL
  AND p.code IN (
      'UNIVERSITY_VIEW', 'DEPARTMENT_UPDATE',
      'STUDENT_CREATE', 'STUDENT_UPDATE', 'STUDENT_VERIFY',
      'QUESTION_CREATE', 'EXAM_CREATE', 'EXAM_UPDATE', 'REPORT_VIEW'
  )
ON CONFLICT DO NOTHING;

INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code = 'EVALUATOR' AND r.university_id IS NULL
  AND p.code IN ('UNIVERSITY_VIEW', 'QUESTION_CREATE', 'REPORT_VIEW')
ON CONFLICT DO NOTHING;

INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code = 'INVIGILATOR' AND r.university_id IS NULL
  AND p.code IN ('UNIVERSITY_VIEW', 'MONITORING_VIEW', 'INCIDENT_REVIEW')
ON CONFLICT DO NOTHING;

INSERT INTO tenant_role_permissions (role_id, permission_id)
SELECT r.id, p.id FROM tenant_roles r JOIN tenant_permissions p ON TRUE
WHERE r.code = 'CANDIDATE' AND r.university_id IS NULL
  AND p.code IN ('UNIVERSITY_VIEW')
ON CONFLICT DO NOTHING;
