import type { Role } from "../../shared/roles";

export type PortalNavigationItem = { label: string; path: string; exact?: boolean };

export function managementNavigation(role: Role): PortalNavigationItem[] {
  if (role === "STUDENT" || role === "VENDOR") return [];
  const isAdmin = role === "ADMIN" || role === "SUPER_ADMIN"
    || role === "UNIVERSITY_ADMIN" || role === "EXAM_CONTROLLER";
  const isDept = role === "DEPARTMENT" || role === "DEPARTMENT_ADMIN" || role === "FACULTY";
  const base = isDept ? "/department"
    : role === "CONSULTANT" ? "/consultant"
      : role === "TEAMLEADER" ? "/teamleader" : "/admin";
  const items: PortalNavigationItem[] = [
    { label: isDept || role === "CONSULTANT" || role === "TEAMLEADER"
      ? "Examination assignments" : "Examinations", path: base, exact: true },
  ];
  if (isAdmin || isDept) {
    items.push({ label: "Question Bank", path: `${base}/question-bank` });
    items.push({ label: isAdmin ? "Departments" : "My departments", path: `${base}/departments` });
  }
  if (isAdmin) {
    items.push({ label: "Universities", path: "/admin/universities" });
    items.push({ label: "Academic Masters", path: "/admin/academic-masters" });
    items.push({ label: "Academic Structure", path: "/admin/academic-structure" });
    items.push({ label: "Subjects", path: "/admin/subjects" });
    items.push({ label: "Student Enrolments", path: "/admin/student-enrolments" });
    items.push({ label: "Marks & Timeframes", path: "/admin/assessment-schemes" });
    items.push({ label: "Descriptive Qs", path: "/admin/descriptive-questions" });
    items.push({ label: "Approvals", path: "/admin/approvals" });
    items.push({ label: "Enrolments", path: "/admin/enrolments" });
    items.push({ label: "Profile", path: "/admin/profile" });
  }
  if (isDept) {
    items.push({ label: "Approvals", path: "/department/approvals" });
    items.push({ label: "Profile", path: "/department/profile" });
  }
  return items;
}

export function selectedNavigationPath(items: PortalNavigationItem[], pathname: string): string | false {
  const normalizedPath = pathname.replace(/\/+$/, "") || "/";
  return items.find((item) => normalizedPath === item.path
    || (!item.exact && normalizedPath.startsWith(`${item.path}/`)))?.path ?? false;
}
