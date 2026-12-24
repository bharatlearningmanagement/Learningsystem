import { Box, Button, Chip, Paper, Stack, Typography } from "@mui/material";

export type ReadinessCheckStatus = "PASSED" | "FAILED" | "WARNING" | "NOT_APPLICABLE";

export type ReadinessCheck = {
  code: string;
  name: string;
  status: ReadinessCheckStatus;
  message: string;
  requiredAction?: string | null;
};

export type ExamReadinessResult = {
  examId: string;
  readinessType: "APPROVAL_READINESS" | "PUBLICATION_READINESS" | "EXAM_START_READINESS";
  ready: boolean;
  checks: ReadinessCheck[];
};

type Props = {
  result: ExamReadinessResult;
  onAction?: (requiredAction: string) => void;
};

const ACTION_LABEL: Record<string, string> = {
  CONFIGURE_SCHEDULE: "Configure Schedule",
  CONFIGURE_SECTIONS: "Configure Sections",
  CONFIGURE_SETTINGS: "Configure Settings",
  CONFIGURE_PAPER: "Build Question Paper",
  APPROVE_EXAM: "Approve Exam",
};

const STATUS_META: Record<
  ReadinessCheckStatus,
  { color: "success" | "error" | "warning" | "default"; symbol: string; label: string }
> = {
  PASSED: { color: "success", symbol: "✓", label: "Complete" },
  FAILED: { color: "error", symbol: "✕", label: "Incomplete" },
  WARNING: { color: "warning", symbol: "!", label: "Warning" },
  NOT_APPLICABLE: { color: "default", symbol: "–", label: "N/A" },
};

/**
 * Reusable compact checklist for APPROVAL_READINESS, PUBLICATION_READINESS,
 * and EXAM_START_READINESS with one-click corrective actions.
 */
export default function ExaminationReadinessChecklist({ result, onAction }: Props) {
  return (
    <Paper variant="outlined" sx={{ p: 2, borderRadius: 2.5 }}>
      <Stack spacing={1.25}>
        <Stack
          direction="row"
          spacing={1}
          sx={{ justifyContent: "space-between", alignItems: "center", flexWrap: "wrap" }}
        >
          <Typography variant="subtitle2" sx={{ fontWeight: 700, color: "primary.dark" }}>
            {result.readinessType.replaceAll("_", " ")}
          </Typography>
          <Chip
            size="small"
            color={result.ready ? "success" : "error"}
            label={result.ready ? "Ready" : "Not Ready"}
            sx={{ fontWeight: 700 }}
          />
        </Stack>

        <Stack spacing={0.75}>
          {result.checks.map((check) => {
            const meta = STATUS_META[check.status];
            const actionText = check.requiredAction ? ACTION_LABEL[check.requiredAction] : null;
            return (
              <Box
                key={check.code}
                sx={{
                  p: 1.25,
                  borderRadius: 2,
                  border: "1px solid",
                  borderColor:
                    check.status === "FAILED"
                      ? "error.light"
                      : check.status === "WARNING"
                        ? "warning.light"
                        : "divider",
                  bgcolor:
                    check.status === "FAILED"
                      ? "#FEF2F2"
                      : check.status === "WARNING"
                        ? "#FFFBEB"
                        : "#F8FAFC",
                }}
              >
                <Stack
                  direction={{ xs: "column", sm: "row" }}
                  spacing={1}
                  sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}
                >
                  <Box sx={{ minWidth: 0 }}>
                    <Stack direction="row" spacing={0.75} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                      <Chip size="small" color={meta.color} label={`${meta.symbol} ${meta.label}`} />
                      <Typography variant="body2" sx={{ fontWeight: 700 }}>
                        {check.name}
                      </Typography>
                    </Stack>
                    <Typography variant="caption" color="text.secondary" sx={{ display: "block", mt: 0.25 }}>
                      {check.message}
                    </Typography>
                  </Box>
                  {check.status !== "PASSED" && actionText && check.requiredAction && onAction && (
                    <Button
                      size="small"
                      variant={check.status === "FAILED" ? "contained" : "outlined"}
                      color={check.status === "FAILED" ? "primary" : "warning"}
                      onClick={() => onAction(check.requiredAction!)}
                      sx={{ flexShrink: 0 }}
                    >
                      {actionText}
                    </Button>
                  )}
                </Stack>
              </Box>
            );
          })}
        </Stack>
      </Stack>
    </Paper>
  );
}
