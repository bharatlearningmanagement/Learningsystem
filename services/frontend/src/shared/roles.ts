export const ROLES = [
  "STUDENT",
  "DEPARTMENT",
  "CONSULTANT",
  "TEAMLEADER",
  "VENDOR",
  "ADMIN",
  "SUPER_ADMIN",
  "EXAMINER",
  "PROCTOR",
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
  EXAMINER: "/admin",
  PROCTOR: "/admin",
};
