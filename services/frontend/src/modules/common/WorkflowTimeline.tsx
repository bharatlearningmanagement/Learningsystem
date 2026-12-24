import { useMemo, useState } from "react";
import { Paper, Stack } from "@mui/material";
import type { ResolvedActor } from "../../shared/useUserDirectory";
import ApprovalSummaryCard from "./ApprovalSummaryCard";
import ApprovalProgressTracker from "./ApprovalProgressTracker";
import CurrentApprovalStage from "./CurrentApprovalStage";
import ApprovalHistoryDrawer from "./ApprovalHistoryDrawer";

export type TimelineStepStatus =
  | "COMPLETED"
  | "IN_PROGRESS"
  | "PENDING"
  | "REJECTED"
  | "RETURNED"
  | "NOT_STARTED"
  | "SKIPPED"
  | "CANCELLED";

export type WorkflowTimelineStep = {
  stepNumber: number;
  stepName: string;
  assignedRole?: string | null;
  performedByName?: string | null;
  performedByEmail?: string | null;
  performedByRole?: string | null;
  action?: string | null;
  timestamp?: string | null;
  comments?: string | null;
  status: TimelineStepStatus;
};

type Props = {
  title?: string;
  steps: WorkflowTimelineStep[];
  currentStatus?: string | null;
  currentStage?: string | null;
  pendingWith?: string | null;
  createdBy?: ResolvedActor | null;
  submittedBy?: ResolvedActor | null;
  submittedAt?: string | null;
};

/**
 * Compact Approval Journey orchestrator:
 * - ApprovalSummaryCard (status, progress, Created By / Submitted By, History button)
 * - ApprovalProgressTracker (horizontal, auto-focus on current stage, smart grouping)
 * - CurrentApprovalStage (highlighted active/latest stage)
 * - ApprovalHistoryDrawer (on-demand searchable/filterable expandable history)
 */
export default function WorkflowTimeline({
  title = "Approval Journey",
  steps,
  currentStatus,
  currentStage,
  pendingWith,
  createdBy,
  submittedBy,
  submittedAt,
}: Props) {
  const [drawerOpen, setDrawerOpen] = useState(false);

  const completedCount = useMemo(
    () => steps.filter((s) => s.status === "COMPLETED").length,
    [steps],
  );

  const activeStep = useMemo(() => {
    const pending = steps.find((s) => s.status === "IN_PROGRESS" || s.status === "PENDING");
    if (pending) return pending;
    const problem = steps.find(
      (s) => s.status === "RETURNED" || s.status === "REJECTED" || s.status === "CANCELLED",
    );
    if (problem) return problem;
    return steps[steps.length - 1] ?? null;
  }, [steps]);

  if (steps.length === 0) return null;

  return (
    <Paper variant="outlined" sx={{ p: { xs: 1.5, sm: 2 }, borderRadius: 2.5 }}>
      <Stack spacing={1.5}>
        <ApprovalSummaryCard
          title={title}
          currentStatus={currentStatus}
          currentStage={currentStage ?? activeStep?.stepName}
          pendingWith={pendingWith}
          createdBy={createdBy}
          submittedBy={submittedBy}
          submittedAt={submittedAt}
          completedCount={completedCount}
          totalCount={steps.length}
          historyCount={steps.length}
          onOpenHistory={() => setDrawerOpen(true)}
        />

        <ApprovalProgressTracker steps={steps} />

        {activeStep && <CurrentApprovalStage step={activeStep} />}
      </Stack>

      <ApprovalHistoryDrawer
        open={drawerOpen}
        onClose={() => setDrawerOpen(false)}
        title={`${title} — History`}
        steps={steps}
      />
    </Paper>
  );
}
