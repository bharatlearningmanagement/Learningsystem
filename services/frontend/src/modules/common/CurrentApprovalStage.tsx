import type { ReactNode } from "react";
import { Box, Chip, Stack, Typography } from "@mui/material";
import type { WorkflowTimelineStep } from "./WorkflowTimeline";

type Props = {
  step: WorkflowTimelineStep;
  actions?: ReactNode;
};

function formatDate(iso?: string | null): string {
  if (!iso) return "";
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? iso : d.toLocaleString();
}

export default function CurrentApprovalStage({ step, actions }: Props) {
  const isActionNeeded = step.status === "PENDING" || step.status === "IN_PROGRESS";
  const isProblem = step.status === "REJECTED" || step.status === "RETURNED" || step.status === "CANCELLED";

  return (
    <Box
      sx={{
        p: 1.5,
        borderRadius: 2,
        border: "1px solid",
        borderColor: isProblem ? "error.light" : isActionNeeded ? "warning.light" : "success.light",
        bgcolor: isProblem ? "#FEF2F2" : isActionNeeded ? "#FFFBEB" : "#F0FDF4",
      }}
    >
      <Stack
        direction={{ xs: "column", sm: "row" }}
        spacing={1}
        sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}
      >
        <Box sx={{ minWidth: 0 }}>
          <Stack direction="row" spacing={1} useFlexGap sx={{ alignItems: "center", flexWrap: "wrap" }}>
            <Typography variant="overline" sx={{ fontWeight: 700, letterSpacing: ".06em", color: "text.secondary" }}>
              {isActionNeeded ? "Current Approval" : "Latest Stage"}
            </Typography>
            <Chip
              size="small"
              color={isProblem ? "error" : isActionNeeded ? "warning" : "success"}
              label={step.status.replaceAll("_", " ")}
              sx={{ fontWeight: 700 }}
            />
          </Stack>
          <Typography variant="body2" sx={{ fontWeight: 700 }}>
            {step.stepName}
          </Typography>
          <Typography variant="caption" color="text.secondary">
            {step.performedByName
              ? `By ${step.performedByName}${step.performedByRole ? ` (${step.performedByRole})` : ""}`
              : step.assignedRole
                ? `Assigned to: ${step.assignedRole}`
                : ""}
            {step.timestamp ? ` · ${formatDate(step.timestamp)}` : ""}
          </Typography>
          {step.comments && (
            <Typography variant="caption" sx={{ display: "block", fontStyle: "italic", color: "text.secondary", mt: 0.25 }}>
              &ldquo;{step.comments}&rdquo;
            </Typography>
          )}
        </Box>
        {actions && <Stack direction="row" spacing={1} sx={{ flexShrink: 0, flexWrap: "wrap" }}>{actions}</Stack>}
      </Stack>
    </Box>
  );
}
