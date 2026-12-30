import type { Role } from "../../shared/roles";

export type PortalNavigationItem = {
  label: string;
  path: string;
  exact?: boolean;
  group?: string;
};

export function isPlatformOrMultiUniversityRole(role: Role | null | undefined): boolean {
  return (
    role === "PLATFORM_SUPER_ADMIN" ||
    role === "SUPER_ADMIN" ||
    role === "MULTI_UNIVERSITY_ADMIN"
  );
}

export function profilePathForRole(role: Role | null | undefined): string {
  if (role === "STUDENT") return "/student/profile";
  if (role === "DEPARTMENT" || role === "DEPARTMENT_ADMIN" || role === "FACULTY") {
    return "/department/profile";
  }
  if (role === "CONSULTANT") return "/consultant/profile";
  if (role === "TEAMLEADER") return "/teamleader/profile";
  if (role === "VENDOR") return "/vendor/profile";
  return "/admin/profile";
}

export function managementNavigation(role: Role): PortalNavigationItem[] {
  if (role === "STUDENT") return [];
  if (role === "VENDOR") {
    return [
      { label: "Admissions", path: "/vendor/admissions" },
      { label: "My Profile", path: "/vendor/profile" },
    ];
  }
  if (role === "CONSULTANT") {
    return [
      { label: "Admissions", path: "/consultant/admissions" },
      { label: "Examination assignments", path: "/consultant", exact: true },
      { label: "My Profile", path: "/consultant/profile" },
    ];
  }
  if (role === "TEAMLEADER") {
    return [
      { label: "Admissions", path: "/teamleader/admissions" },
      { label: "Examination assignments", path: "/teamleader", exact: true },
      { label: "My Profile", path: "/teamleader/profile" },
    ];
  }

  const isPlatform = role === "PLATFORM_SUPER_ADMIN" || role === "SUPER_ADMIN";
  const isMultiUni = role === "MULTI_UNIVERSITY_ADMIN";
  const isUniAdmin = role === "UNIVERSITY_ADMIN" || role === "ADMIN";
  const isController = role === "EXAM_CONTROLLER";
  const isExaminer = role === "EXAMINER" || role === "EVALUATOR";
  const isProctor = role === "PROCTOR" || role === "INVIGILATOR";
  const isDept = role === "DEPARTMENT" || role === "DEPARTMENT_ADMIN" || role === "FACULTY";

  const base = isDept ? "/department" : "/admin";

  const items: PortalNavigationItem[] = [];

  if (isDept) {
    items.push({ label: "Dashboard", path: "/department/dashboard" });
  } else {
    items.push({ label: "Dashboard", path: "/admin/dashboard" });
  }

  // Platform group
  if (isPlatform) {
    items.push({ label: "Platform Dashboard", path: "/platform", group: "Platform" });
    items.push({ label: "Universities", path: "/admin/universities", group: "Platform" });
  }
  if (isPlatform || isMultiUni) {
    items.push({ label: "Assigned Universities", path: "/multi-university", group: "Platform" });
  }

  // Primary home tab (top-level, ungrouped for fast access)
  items.push({
    label: isDept
      ? "Examination assignments"
      : isProctor
        ? "Live Examinations"
        : "Examinations",
    path: base,
    exact: true,
  });

  // Proctor / Invigilator: minimal monitoring focus only (Profile is in header menu)
  if (isProctor) {
    return items;
  }

  // Examiner / Evaluator: question & assessment work only
  if (isExaminer) {
    items.push({ label: "Question Bank", path: "/admin/question-bank", group: "Question & Paper" });
    items.push({ label: "Descriptive Qs", path: "/admin/descriptive-questions", group: "Question & Paper" });
    items.push({ label: "Approvals", path: "/admin/approvals", group: "Question & Paper" });
    return items;
  }

  // Department / Faculty
  if (isDept) {
    items.push({ label: "Admissions", path: "/department/admissions" });
    items.push({ label: "Question Bank", path: "/department/question-bank", group: "Department" });
    items.push({ label: "My departments", path: "/department/departments", group: "Department" });
    items.push({ label: "Approvals", path: "/department/approvals", group: "Department" });
    return items;
  }

  // Exam Controller: exam lifecycle, enrolments, schemes, approvals (no RBAC / tenant admin)
  if (isController) {
    items.push({ label: "Question Bank", path: "/admin/question-bank", group: "Question & Paper" });
    items.push({ label: "Blueprints", path: "/admin/blueprints", group: "Question & Paper" });
    items.push({ label: "Descriptive Qs", path: "/admin/descriptive-questions", group: "Question & Paper" });
    items.push({ label: "Marks & Timeframes", path: "/admin/assessment-schemes", group: "Academics" });
    items.push({ label: "Approvals", path: "/admin/approvals", group: "Academics" });
    items.push({ label: "Student Enrolments", path: "/admin/student-enrolments", group: "Students" });
    return items;
  }

  // University Admin: Dashboard first (top-level), then Administration, Operations, Account
  if (role === "UNIVERSITY_ADMIN") {
    return [
      { label: "Dashboard", path: "/admin/dashboard" },
      { label: "Admissions", path: "/admin/admissions" },
      { label: "Department Management", path: "/admin/departments", group: "Administration" },
      { label: "User Management", path: "/admin/users", group: "Administration" },
      { label: "Roles & RBAC", path: "/admin/rbac", group: "Administration" },
      { label: "Assigned Approvals", path: "/admin/approvals", group: "Operations" },
      { label: "Student Enrolments", path: "/admin/student-enrolments", group: "Operations" },
      { label: "My Profile", path: "/admin/profile", group: "Account" },
    ];
  }

  // Platform, Multi-University & Legacy Admin
  if (isPlatform || isMultiUni || isUniAdmin) {
    // Question & Paper group
    items.push({ label: "Question Bank", path: "/admin/question-bank", group: "Question & Paper" });
    items.push({ label: "Blueprints", path: "/admin/blueprints", group: "Question & Paper" });
    items.push({ label: "Descriptive Qs", path: "/admin/descriptive-questions", group: "Question & Paper" });
    items.push({ label: "Approvals", path: "/admin/approvals", group: "Question & Paper" });

    // Academics group
    items.push({ label: "Academic Masters", path: "/admin/academic-masters", group: "Academics" });
    items.push({ label: "Academic Structure", path: "/admin/academic-structure", group: "Academics" });
    items.push({ label: "Subjects", path: "/admin/subjects", group: "Academics" });
    items.push({ label: "Marks & Timeframes", path: "/admin/assessment-schemes", group: "Academics" });

    // Students group
    items.push({ label: "Admissions", path: "/admin/admissions", group: "Students" });
    items.push({ label: "Student Enrolments", path: "/admin/student-enrolments", group: "Students" });

    // Platform Super Admin & University Admin: segregated Department Management, User Management, and Roles & RBAC
    if (isPlatform || isUniAdmin) {
      items.push({ label: "Department Management", path: "/admin/departments", group: "University Configuration" });
      items.push({ label: "User Management", path: "/admin/users", group: "University Configuration" });
      items.push({ label: "Roles & RBAC", path: "/admin/rbac", group: "University Configuration" });
    }
    return items;
  }

  // Consultant / TeamLeader
  return items;
}

export function selectedNavigationPath(items: PortalNavigationItem[], pathname: string): string | false {
  const normalizedPath = pathname.replace(/\/+$/, "") || "/";
  return items.find((item) => normalizedPath === item.path
    || (!item.exact && normalizedPath.startsWith(`${item.path}/`)))?.path ?? false;
}
