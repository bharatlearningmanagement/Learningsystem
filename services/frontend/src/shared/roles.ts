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
