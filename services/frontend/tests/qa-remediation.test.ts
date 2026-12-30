import test from "node:test";
import assert from "node:assert/strict";
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
import {
  inferTabFromFilters,
  syncApprovalTabFilters,
} from "../src/modules/common/approvalWorkflowFilters.ts";

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const FRONTEND_SRC = path.resolve(__dirname, "../src");

const EXAM_MANAGEMENT_PAGES = [
  { file: "modules/common/ExamManagementDashboard.tsx", expectedHooks: 1 },
  { file: "modules/common/ExamAssignmentDashboard.tsx", expectedHooks: 1 },
  { file: "modules/common/AssessmentSchemesPage.tsx", expectedHooks: 1 },
  { file: "modules/common/SubjectsPage.tsx", expectedHooks: 2 },
  { file: "modules/common/UniversityMasterPage.tsx", expectedHooks: 1 },
  { file: "modules/common/QuestionBankPage.tsx", expectedHooks: 1 },
  { file: "modules/common/AcademicStructurePage.tsx", expectedHooks: 1 },
  { file: "modules/common/StudentEnrolmentsPage.tsx", expectedHooks: 1 },
  { file: "modules/common/ApprovalWorkflowsPage.tsx", expectedHooks: 1 },
  { file: "modules/common/PlatformAdminPage.tsx", expectedHooks: 2 },
  { file: "modules/common/QuestionPaperBlueprintPage.tsx", expectedHooks: 1 },
];

test("QA-06: all 12 exam-management useUnifiedQuery consumers pass exportJobBase '/v1/exports/jobs'", () => {
  for (const { file, expectedHooks } of EXAM_MANAGEMENT_PAGES) {
    const content = fs.readFileSync(path.join(FRONTEND_SRC, file), "utf8");
    const hookMatches = content.match(/useUnifiedQuery\s*</g) ?? [];
    const jobBaseMatches = content.match(/exportJobBase:\s*"\/v1\/exports\/jobs"/g) ?? [];
    assert.equal(
      hookMatches.length,
      expectedHooks,
      `${file} should have ${expectedHooks} useUnifiedQuery call(s)`,
    );
    assert.equal(
      jobBaseMatches.length,
      expectedHooks,
      `${file} must pass exportJobBase: "/v1/exports/jobs" in every useUnifiedQuery config`,
    );
  }

  const academicMasters = fs.readFileSync(
    path.join(FRONTEND_SRC, "modules/common/AcademicMastersPage.tsx"),
    "utf8",
  );
  assert.match(
    academicMasters,
    /exportJobBase:\s*tab\s*!==\s*"departments"\s*\?\s*"\/v1\/exports\/jobs"\s*:\s*undefined/,
    "AcademicMastersPage.tsx must pass exportJobBase: '/v1/exports/jobs' only when tab !== 'departments'",
  );
});

test("QA-07: syncApprovalTabFilters maps tabs cleanly without leaking prior tab filters", () => {
  const userId = "11111111-1111-1111-1111-111111111111";
  const withEntityType = [{ field: "entityType", operator: "EQUALS" as const, value: "QUESTION_PAPER" }];

  const approvals = syncApprovalTabFilters(withEntityType, "approvals", userId);
  assert.deepEqual(approvals, [
    { field: "entityType", operator: "EQUALS", value: "QUESTION_PAPER" },
    { field: "status", operator: "IN", value: ["PENDING", "IN_REVIEW"] },
  ]);

  const submissions = syncApprovalTabFilters(approvals, "submissions", userId);
  assert.deepEqual(submissions, [
    { field: "entityType", operator: "EQUALS", value: "QUESTION_PAPER" },
    { field: "submittedBy", operator: "EQUALS", value: userId },
  ]);

  const returned = syncApprovalTabFilters(submissions, "returned", userId);
  assert.deepEqual(returned, [
    { field: "entityType", operator: "EQUALS", value: "QUESTION_PAPER" },
    { field: "status", operator: "EQUALS", value: "RETURNED" },
  ]);

  const history = syncApprovalTabFilters(returned, "history", userId);
  assert.deepEqual(history, [
    { field: "entityType", operator: "EQUALS", value: "QUESTION_PAPER" },
    { field: "status", operator: "IN", value: ["APPROVED", "REJECTED"] },
  ]);

  const submissionsWithoutUser = syncApprovalTabFilters(history, "submissions", null);
  assert.deepEqual(submissionsWithoutUser, [
    { field: "entityType", operator: "EQUALS", value: "QUESTION_PAPER" },
  ]);

  assert.equal(inferTabFromFilters(approvals), "approvals");
  assert.equal(inferTabFromFilters(submissions), "submissions");
  assert.equal(inferTabFromFilters(returned), "returned");
  assert.equal(inferTabFromFilters(history), "history");
  assert.equal(inferTabFromFilters(withEntityType), null);
});

test("QA-10: App.tsx lazy-loads ProfilePage and LmsPanelPage instead of statically importing them", () => {
  const appTsx = fs.readFileSync(path.join(FRONTEND_SRC, "app/App.tsx"), "utf8");
  assert.doesNotMatch(appTsx, /^import\s+ProfilePage\s+from/m);
  assert.doesNotMatch(appTsx, /^import\s+LmsPanelPage\s+from/m);
  assert.match(appTsx, /const\s+ProfilePage\s*=\s*lazy\(\s*\(\)\s*=>\s*import\(["']\.\.\/modules\/common\/ProfilePage["']\)\s*\)/);
  assert.match(appTsx, /const\s+LmsPanelPage\s*=\s*lazy\(\s*\(\)\s*=>\s*import\(["']\.\.\/modules\/lms\/LmsPanelPage["']\)\s*\)/);
  assert.match(appTsx, /<Suspense\b/);
});
