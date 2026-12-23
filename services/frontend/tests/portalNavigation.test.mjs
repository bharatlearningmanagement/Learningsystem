import test from "node:test";
import assert from "node:assert/strict";
import { managementNavigation, selectedNavigationPath } from "../src/modules/common/navigationItems.ts";

test("administrators retain all navigation links and highlight the current page", () => {
  for (const role of ["ADMIN", "SUPER_ADMIN"]) {
    const items = managementNavigation(role);
    assert.deepEqual(items.map((item) => item.path),
      ["/admin", "/admin/question-bank", "/admin/departments", "/admin/universities", "/admin/academic-masters", "/admin/academic-structure", "/admin/subjects", "/admin/student-enrolments", "/admin/assessment-schemes", "/admin/descriptive-questions", "/admin/approvals", "/admin/enrolments", "/admin/profile"]);
    for (const item of items) {
      assert.equal(selectedNavigationPath(items, item.path), item.path);
      assert.equal(selectedNavigationPath(items, `${item.path}/`), item.path);
    }
  }
});

test("department navigation remains available and does not expose admin sections", () => {
  const items = managementNavigation("DEPARTMENT");
  assert.deepEqual(items.map((item) => item.path),
    ["/department", "/department/question-bank", "/department/departments", "/department/approvals", "/department/profile"]);
  for (const item of items) assert.equal(selectedNavigationPath(items, item.path), item.path);
  assert.equal(selectedNavigationPath(items, "/department/question-bank/version"), "/department/question-bank");
  assert.equal(selectedNavigationPath(items, "/department/question-bank-other"), false);
});

test("other roles only receive their authorised workspace links", () => {
  for (const [role, path] of [["CONSULTANT", "/consultant"], ["TEAMLEADER", "/teamleader"],
    ["EXAMINER", "/admin"], ["PROCTOR", "/admin"]]) {
    const items = managementNavigation(role);
    assert.deepEqual(items.map((item) => item.path), [path]);
    assert.equal(selectedNavigationPath(items, path), path);
    assert.equal(selectedNavigationPath(items, `${path}/question-bank`), false);
  }
  assert.deepEqual(managementNavigation("STUDENT"), []);
  assert.deepEqual(managementNavigation("VENDOR"), []);
});

test("student routes select the matching tab without prefix collisions", () => {
  const items = [{ path: "/student/home", label: "Home" },
    { path: "/student/enrolment", label: "Enrolment" },
    { path: "/student/examination-management", label: "Examination management" }];
  for (const item of items) assert.equal(selectedNavigationPath(items, item.path), item.path);
  assert.equal(selectedNavigationPath(items, "/student/enrolment/details"), "/student/enrolment");
  assert.equal(selectedNavigationPath(items, "/student/enrolment-extra"), false);
});
