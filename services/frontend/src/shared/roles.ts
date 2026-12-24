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
  CONSULTANT: "/consultant",
  TEAMLEADER: "/teamleader",
  VENDOR: "/forbidden",
  ADMIN: "/admin",
  SUPER_ADMIN: "/admin",
  PLATFORM_SUPER_ADMIN: "/platform",
  MULTI_UNIVERSITY_ADMIN: "/multi-university",
  EXAMINER: "/admin",
  PROCTOR: "/admin",
  UNIVERSITY_ADMIN: "/admin",
  DEPARTMENT_ADMIN: "/department",
  FACULTY: "/department",
  EXAM_CONTROLLER: "/admin",
  EVALUATOR: "/admin",
  INVIGILATOR: "/admin",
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
