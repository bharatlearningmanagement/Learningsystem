export const ROLES = [
  "STUDENT",
  "DEPARTMENT",
  "CONSULTANT",
  "TEAMLEADER",
  "VENDOR",
  "ADMIN",
  "SUPER_ADMIN",
  "PLATFORM_SUPER_ADMIN",
  "MULTI_UNIVERSITY_ADMIN",
  "EXAMINER",
  "PROCTOR",
  "UNIVERSITY_ADMIN",
  "DEPARTMENT_ADMIN",
  "FACULTY",
  "EXAM_CONTROLLER",
  "EVALUATOR",
  "INVIGILATOR",
] as const;
export type Role = (typeof ROLES)[number];

export function isRole(value: unknown): value is Role {
  return typeof value === "string" && (ROLES as readonly string[]).includes(value);
}

export const ROLE_HOME: Record<Role, string> = {
  STUDENT: "/student",
  DEPARTMENT: "/department",
  CONSULTANT: "/consultant/admissions",
  TEAMLEADER: "/teamleader/admissions",
  VENDOR: "/vendor/admissions",
  ADMIN: "/admin/dashboard",
  SUPER_ADMIN: "/admin/dashboard",
  PLATFORM_SUPER_ADMIN: "/admin/dashboard",
  MULTI_UNIVERSITY_ADMIN: "/admin/dashboard",
  EXAMINER: "/admin/dashboard",
  PROCTOR: "/admin/dashboard",
  UNIVERSITY_ADMIN: "/admin/dashboard",
  DEPARTMENT_ADMIN: "/department/dashboard",
  FACULTY: "/department",
  EXAM_CONTROLLER: "/admin/dashboard",
  EVALUATOR: "/admin/dashboard",
  INVIGILATOR: "/admin/dashboard",
};

export const ROLE_DISPLAY_LABEL: Record<string, string> = {
  PLATFORM_SUPER_ADMIN: "Platform Super Admin",
  SUPER_ADMIN: "Super Admin",
  MULTI_UNIVERSITY_ADMIN: "Multi-University Admin",
  UNIVERSITY_ADMIN: "University Admin",
  ADMIN: "University Admin",
  EXAM_CONTROLLER: "Exam Controller",
  DEPARTMENT_ADMIN: "Department Admin",
  DEPARTMENT: "Department",
  FACULTY: "Faculty",
  EXAMINER: "Examiner",
  EVALUATOR: "Evaluator",
  PROCTOR: "Proctor",
  INVIGILATOR: "Invigilator",
  CONSULTANT: "Consultant (Admin)",
  TEAMLEADER: "Team Leader",
  VENDOR: "Vendor / Executive",
  STUDENT: "Student",
};

export function roleDisplayLabel(role: string | null | undefined): string {
  if (!role) return "—";
  return ROLE_DISPLAY_LABEL[role] ?? role.replaceAll("_", " ");
}

const ROLE_HIERARCHY_RANK: Record<string, number> = {
  PLATFORM_SUPER_ADMIN: 1,
  SUPER_ADMIN: 1,
  MULTI_UNIVERSITY_ADMIN: 2,
  UNIVERSITY_ADMIN: 3,
  ADMIN: 3,
  EXAM_CONTROLLER: 4,
  DEPARTMENT_ADMIN: 5,
  DEPARTMENT: 5,
  FACULTY: 6,
  EXAMINER: 6,
  EVALUATOR: 6,
  PROCTOR: 6,
  INVIGILATOR: 6,
  CONSULTANT: 7,
  TEAMLEADER: 8,
  VENDOR: 9,
  STUDENT: 10,
};

/**
 * Returns true if a user holding `actorRole` is allowed to view a user
 * whose roles are `targetRoles` in the same university.
 * Always excludes STUDENT accounts from staff/admin tables.
 */
export function isRoleVisibleInHierarchy(
  actorRole: string | null | undefined,
  targetRoles: string[],
): boolean {
  if (!actorRole || targetRoles.length === 0) return false;
  // Never display pure STUDENT accounts in staff/university user tables
  const nonStudentRoles = targetRoles.filter((r) => r !== "STUDENT");
  if (nonStudentRoles.length === 0) return false;

  const actorRank = ROLE_HIERARCHY_RANK[actorRole] ?? 99;
  // Platform / Super Admin sees all staff roles in the active university
  if (actorRank === 1) return true;

  // Consultant -> only Team Leader & Vendor
  if (actorRole === "CONSULTANT") {
    return nonStudentRoles.every((r) => r === "TEAMLEADER" || r === "VENDOR");
  }
  // Team Leader -> only Vendor
  if (actorRole === "TEAMLEADER") {
    return nonStudentRoles.every((r) => r === "VENDOR");
  }

  // Everyone else sees ONLY roles strictly below their own rank
  // (e.g., UNIVERSITY_ADMIN (3) sees EXAM_CONTROLLER (4), DEPARTMENT_ADMIN (5), EXAMINER (6), PROCTOR (6), etc.,
  //  and NEVER sees PLATFORM_SUPER_ADMIN (1) or MULTI_UNIVERSITY_ADMIN (2)).
  const highestTargetRank = Math.min(
    ...nonStudentRoles.map((r) => ROLE_HIERARCHY_RANK[r] ?? 99),
  );
  return highestTargetRank > actorRank;
}

const APPROVER_ROLES = new Set<string>([
  "PLATFORM_SUPER_ADMIN",
  "SUPER_ADMIN",
  "MULTI_UNIVERSITY_ADMIN",
  "UNIVERSITY_ADMIN",
  "ADMIN",
  "EXAM_CONTROLLER",
]);

const WORKFLOW_TRANSITION_ROLES = new Set<string>([
  ...APPROVER_ROLES,
  "DEPARTMENT_ADMIN",
  "DEPARTMENT",
]);

/**
 * Matches backend @PreAuthorize on Examination, Question Paper Blueprint,
 * Assessment Scheme, and Question Bank publish/approve endpoints.
 */
export function canApproveExams(role: string | null | undefined): boolean {
  return Boolean(role && APPROVER_ROLES.has(role));
}

/**
 * Matches backend @PreAuthorize on /api/v1/academic/approvals/{id}/transition.
 */
export function canTransitionWorkflow(role: string | null | undefined): boolean {
  return Boolean(role && WORKFLOW_TRANSITION_ROLES.has(role));
}

export type RoleMasterEntry = {
  roleId: number;
  roleCode: string;
  roleName: string;
  roleType: "ADMIN" | "ACADEMIC";
  mappedSystemRole: Role;
};

/**
 * Canonical 12-role master mapping (aligned with V37__roles_master_and_mapping.sql)
 * bridging IIMT CDOE LMS role codes to existing EMUMS JWT/RBAC roles.
 */
export const ROLE_MASTER: readonly RoleMasterEntry[] = [
  { roleId: 1, roleCode: "DEPT_SUPER_ADMIN", roleName: "Department Super Admin", roleType: "ADMIN", mappedSystemRole: "PLATFORM_SUPER_ADMIN" },
  { roleId: 2, roleCode: "CONSULTANT_ADMIN", roleName: "Consultant Admin", roleType: "ADMIN", mappedSystemRole: "CONSULTANT" },
  { roleId: 3, roleCode: "TEAM_LEADER", roleName: "Team Leader", roleType: "ADMIN", mappedSystemRole: "TEAMLEADER" },
  { roleId: 4, roleCode: "VENDOR_EXECUTIVE", roleName: "Vendor / Executive", roleType: "ADMIN", mappedSystemRole: "VENDOR" },
  { roleId: 5, roleCode: "STUDENT", roleName: "Student", roleType: "ACADEMIC", mappedSystemRole: "STUDENT" },
  { roleId: 6, roleCode: "LMS_ADMIN", roleName: "LMS Administrator", roleType: "ACADEMIC", mappedSystemRole: "UNIVERSITY_ADMIN" },
  { roleId: 7, roleCode: "FACULTY", roleName: "Faculty / Instructor", roleType: "ACADEMIC", mappedSystemRole: "FACULTY" },
  { roleId: 8, roleCode: "COURSE_COORDINATOR", roleName: "Course Coordinator", roleType: "ACADEMIC", mappedSystemRole: "DEPARTMENT_ADMIN" },
  { roleId: 9, roleCode: "EXAM_COORDINATOR", roleName: "Examination Coordinator", roleType: "ACADEMIC", mappedSystemRole: "EXAM_CONTROLLER" },
  { roleId: 10, roleCode: "EXAMINER", roleName: "Examiner / Evaluator", roleType: "ACADEMIC", mappedSystemRole: "EXAMINER" },
  { roleId: 11, roleCode: "RESULT_CONTROLLER", roleName: "Result Controller", roleType: "ACADEMIC", mappedSystemRole: "EXAM_CONTROLLER" },
  { roleId: 12, roleCode: "RESULT_PUBLISHER", roleName: "Result Publisher", roleType: "ACADEMIC", mappedSystemRole: "UNIVERSITY_ADMIN" },
];
