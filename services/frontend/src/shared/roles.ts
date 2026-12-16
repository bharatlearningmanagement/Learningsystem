export const ROLES = ["STUDENT", "DEPARTMENT", "CONSULTANT", "TEAMLEADER","ADMIN"] as const;
export type Role = (typeof ROLES)[number];

export function isRole(value: unknown): value is Role {
  return typeof value === "string" && (ROLES as readonly string[]).includes(value);
}

export const ROLE_HOME: Record<Role, string> = {
  STUDENT: "/student",
  DEPARTMENT: "/inspector",
  CONSULTANT: "/consultant",
  TEAMLEADER: "/teamleader",
  ADMIN: "/admin",
};
