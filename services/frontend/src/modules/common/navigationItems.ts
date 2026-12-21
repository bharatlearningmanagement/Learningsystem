import type { Role } from "../../shared/roles";

export type PortalNavigationItem = { label: string; path: string; exact?: boolean };

export function managementNavigation(role: Role): PortalNavigationItem[] {
  if (role === "STUDENT" || role === "VENDOR") return [];
  const isAdmin = role === "ADMIN" || role === "SUPER_ADMIN";
  const base = role === "DEPARTMENT" ? "/department"
    : role === "CONSULTANT" ? "/consultant"
      : role === "TEAMLEADER" ? "/teamleader" : "/admin";
  const items: PortalNavigationItem[] = [
    { label: role === "DEPARTMENT" || role === "CONSULTANT" || role === "TEAMLEADER"
      ? "Examination assignments" : "Examinations", path: base, exact: true },
  ];
  if (isAdmin || role === "DEPARTMENT") {
    items.push({ label: "Question Bank", path: `${base}/question-bank` });
    items.push({ label: isAdmin ? "Departments" : "My departments", path: `${base}/departments` });
  }
  if (isAdmin) items.push({ label: "Enrolments", path: "/admin/enrolments" });
  return items;
}

export function selectedNavigationPath(items: PortalNavigationItem[], pathname: string): string | false {
  const normalizedPath = pathname.replace(/\/+$/, "") || "/";
  return items.find((item) => normalizedPath === item.path
    || (!item.exact && normalizedPath.startsWith(`${item.path}/`)))?.path ?? false;
}
