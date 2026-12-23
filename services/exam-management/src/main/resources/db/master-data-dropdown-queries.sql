-- ============================================================================
-- MASTER DATA DROPDOWN & FLOW QUERY PACK (PER TAB / PER MODULE)
-- Schema: exam_management
-- Purpose: Reference queries driving every dropdown, cascading filter,
--          tab view, and SaaS utilization metric in the application.
-- ============================================================================

SET search_path TO exam_management;

-- ============================================================================
-- TAB 1: PLATFORM ADMIN (/platform)
-- ============================================================================

-- 1.1 Tenants Dropdown / Directory with Plan & Status
SELECT u.id, u.tenant_key, u.code, u.name, u.university_type, u.status,
       sp.code AS plan_code, us.status AS subscription_status, u.is_default
FROM universities u
LEFT JOIN university_subscriptions us ON us.university_id = u.id
LEFT JOIN subscription_plans sp ON sp.id = us.plan_id
ORDER BY u.status, u.name;

-- 1.2 Subscription Plans Dropdown
SELECT id, code, name, max_students, max_admins, max_exams,
       max_concurrent_exams, storage_quota_gb,
       video_recording_enabled, ai_proctoring_enabled, advanced_reporting_enabled
FROM subscription_plans
WHERE status = 'ACTIVE'
ORDER BY max_students;

-- 1.3 Platform Tenant Utilization vs Plan Limits
SELECT u.code, u.name, sp.code AS plan_code,
       sp.max_students,
       (SELECT COUNT(*) FROM student_enrolments se WHERE se.university_id = u.id AND se.enrolment_status = 'ACTIVE') AS active_students,
       sp.max_exams,
       (SELECT COUNT(*) FROM examinations e WHERE e.university_id = u.id AND e.deleted_at IS NULL) AS total_exams,
       sp.max_admins,
       (SELECT COUNT(*) FROM user_university_assignments a WHERE a.university_id = u.id AND a.status = 'ACTIVE') AS active_users
FROM universities u
LEFT JOIN university_subscriptions us ON us.university_id = u.id
LEFT JOIN subscription_plans sp ON sp.id = us.plan_id
ORDER BY u.name;

-- ============================================================================
-- TAB 2: MULTI-UNIVERSITY SWITCHER (/multi-university)
-- ============================================================================

-- 2.1 Active Universities Assigned to a User (:user_id)
SELECT a.id AS assignment_id, u.id AS university_id, u.tenant_key, u.code, u.name,
       a.is_default, array_agg(r.code ORDER BY r.code) AS roles
FROM user_university_assignments a
JOIN universities u ON u.id = a.university_id
LEFT JOIN user_university_role_assignments ura ON ura.assignment_id = a.id AND ura.status = 'ACTIVE'
LEFT JOIN tenant_roles r ON r.id = ura.role_id AND r.status = 'ACTIVE'
WHERE a.user_id = :user_id
  AND a.status = 'ACTIVE'
  AND u.status = 'ACTIVE'
GROUP BY a.id, u.id, u.tenant_key, u.code, u.name, a.is_default
ORDER BY a.is_default DESC, u.name;

-- 2.2 Effective Permissions for User in Selected University (:user_id, :university_id)
SELECT DISTINCT p.code, p.name, p.category, p.scope_level, p.is_sensitive
FROM user_university_assignments a
JOIN user_university_role_assignments ura ON ura.assignment_id = a.id AND ura.status = 'ACTIVE'
JOIN tenant_roles r ON r.id = ura.role_id AND r.status = 'ACTIVE'
JOIN tenant_role_permissions rp ON rp.role_id = r.id
JOIN tenant_permissions p ON p.id = rp.permission_id
WHERE a.user_id = :user_id
  AND a.university_id = :university_id
  AND a.status = 'ACTIVE'
ORDER BY p.category, p.code;

-- ============================================================================
-- TAB 3: ROLES & PERMISSIONS (/admin/rbac)
-- ============================================================================

-- 3.1 Role Dropdown (System + University Custom Roles)
SELECT r.id, r.code, r.name, r.scope_level, r.is_system_role, r.status,
       array_agg(p.code ORDER BY p.code) AS permissions
FROM tenant_roles r
LEFT JOIN tenant_role_permissions rp ON rp.role_id = r.id
LEFT JOIN tenant_permissions p ON p.id = rp.permission_id
WHERE (r.university_id IS NULL OR r.university_id = :university_id)
  AND r.status = 'ACTIVE'
GROUP BY r.id, r.code, r.name, r.scope_level, r.is_system_role, r.status
ORDER BY r.is_system_role DESC, r.scope_level, r.code;

-- 3.2 Granular Permissions Dropdown
SELECT id, code, name, category, scope_level, is_sensitive
FROM tenant_permissions
ORDER BY category, code;

-- ============================================================================
-- TAB 4: UNIVERSITY MASTER & BRANDING (/admin/universities)
-- ============================================================================

SELECT u.id, u.code, u.name, u.short_name, u.university_type, u.timezone, u.status,
       b.display_title, b.tagline, b.primary_color, b.secondary_color, b.accent_color,
       b.logo_url, b.banner_url, b.support_email
FROM universities u
LEFT JOIN university_branding b ON b.university_id = u.id
ORDER BY u.is_default DESC, u.name;

-- ============================================================================
-- TAB 5: ACADEMIC MASTERS (/admin/academic-masters)
-- ============================================================================

-- 5.1 Departments Dropdown (scoped by :university_id)
SELECT id, code, name, status
FROM academic_departments
WHERE university_id = :university_id AND status = 'ACTIVE'
ORDER BY name;

-- 5.2 Programme Types Dropdown
SELECT id, code, name, is_integrated FROM programme_types WHERE status = 'ACTIVE' ORDER BY name;

-- 5.3 Degrees Dropdown
SELECT id, code, name, degree_level FROM degrees WHERE status = 'ACTIVE' ORDER BY degree_level, name;

-- 5.4 Programmes Dropdown (filtered by degree)
SELECT p.id, p.code, p.name, d.code AS degree_code, pt.code AS programme_type_code
FROM programmes p
JOIN degrees d ON d.id = p.degree_id
JOIN programme_types pt ON pt.id = p.programme_type_id
WHERE p.status = 'ACTIVE'
ORDER BY d.code, p.name;

-- 5.5 Specialisations Dropdown
SELECT id, code, name FROM specialisations WHERE status = 'ACTIVE' ORDER BY name;

-- 5.6 Programme Offerings Cascading Dropdown (:university_id)
SELECT po.id, u.code AS university_code, d.code AS department_code,
       p.code AS programme_code, p.name AS programme_name,
       s.code AS specialisation_code, s.name AS specialisation_name
FROM programme_offerings po
JOIN universities u ON u.id = po.university_id
JOIN academic_departments d ON d.id = po.department_id
JOIN programmes p ON p.id = po.programme_id
LEFT JOIN specialisations s ON s.id = po.specialisation_id
WHERE po.university_id = :university_id AND po.status = 'ACTIVE'
ORDER BY d.code, p.name;

-- ============================================================================
-- TAB 6: ACADEMIC STRUCTURE (/admin/academic-structure)
-- ============================================================================

-- 6.1 Academic Sessions Dropdown (:university_id)
SELECT id, session_code, session_name, start_date, end_date, is_current
FROM academic_sessions
WHERE university_id = :university_id AND status = 'ACTIVE'
ORDER BY is_current DESC, start_date DESC;

-- 6.2 Programme Structures -> Academic Years -> Semesters Cascade
SELECT ps.id AS structure_id, po.id AS offering_id, ps.structure_version, ps.academic_pattern,
       ay.year_number, ay.year_name, sem.id AS semester_id, sem.semester_number, sem.semester_name
FROM programme_structures ps
JOIN programme_offerings po ON po.id = ps.programme_offering_id
JOIN academic_years ay ON ay.structure_id = ps.id
JOIN semesters sem ON sem.academic_year_id = ay.id
WHERE po.university_id = :university_id AND ps.status = 'ACTIVE'
ORDER BY ps.id, ay.year_number, sem.semester_number;

-- ============================================================================
-- TAB 7: SUBJECTS & ASSESSMENT SCHEMES (/admin/subjects, /admin/assessment-schemes)
-- ============================================================================

-- 7.1 Subjects Dropdown (:university_id)
SELECT id, subject_code, subject_name, subject_type, default_credits
FROM subjects
WHERE university_id = :university_id AND status = 'ACTIVE'
ORDER BY subject_code;

-- 7.2 Mapped Subjects with Approved Marks Scheme for Exam Creation (:semester_id)
SELECT psm.id AS mapping_id, s.subject_code, s.subject_name, psm.credits, psm.is_mandatory,
       a.id AS assessment_scheme_id, a.maximum_marks, a.passing_marks,
       a.theory_marks, a.practical_marks, a.internal_marks, a.external_marks
FROM programme_subject_mappings psm
JOIN subjects s ON s.id = psm.subject_id
LEFT JOIN assessment_schemes a ON a.programme_subject_mapping_id = psm.id AND a.status = 'APPROVED'
WHERE psm.semester_id = :semester_id AND psm.status = 'ACTIVE'
ORDER BY s.subject_code;

-- ============================================================================
-- TAB 8: QUESTION BANK & EXAMINATIONS (/admin, /admin/question-bank)
-- ============================================================================

-- 8.1 Exam Categories Dropdown
SELECT id, category_code, category_name, description
FROM exam_categories
WHERE is_active = TRUE
ORDER BY category_name;

-- 8.2 Question Bank Subjects Dropdown
SELECT id, name FROM question_bank_subjects ORDER BY name;

-- 8.3 Tenant-Scoped Examinations Overview
SELECT e.id, e.exam_code, e.exam_name, c.category_name, e.exam_type, e.exam_mode,
       e.duration_minutes, e.passing_marks, e.status,
       u.code AS university_code, d.code AS department_code, sess.session_code
FROM examinations e
JOIN exam_categories c ON c.id = e.category_id
LEFT JOIN universities u ON u.id = e.university_id
LEFT JOIN academic_departments d ON d.id = e.department_id
LEFT JOIN academic_sessions sess ON sess.id = e.academic_session_id
WHERE e.deleted_at IS NULL
  AND (:university_id::uuid IS NULL OR e.university_id = :university_id)
ORDER BY e.created_at DESC;
