import { Box, Button, Chip, Paper, Stack, Typography } from "@mui/material";
import type { ResolvedActor } from "../../shared/useUserDirectory";

type Props = {
  title?: string;
  currentStatus?: string | null;
  currentStage?: string | null;
  pendingWith?: string | null;
  createdBy?: ResolvedActor | null;
  submittedBy?: ResolvedActor | null;
  submittedAt?: string | null;
  completedCount: number;
  totalCount: number;
  onOpenHistory?: () => void;
  historyCount?: number;
};

function formatDate(iso?: string | null): string {
  if (!iso) return "";
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? iso : d.toLocaleDateString();
}

function statusChipColor(
  status?: string | null,
): "success" | "warning" | "error" | "info" | "default" {
  switch (status) {
    case "APPROVED":
    case "PUBLISHED":
    case "COMPLETED":
      return "success";
    case "REJECTED":
    case "CANCELLED":
    case "RETURNED":
    case "CHANGES_REQUESTED":
      return "error";
    case "PENDING":
    case "IN_REVIEW":
    case "READY_FOR_REVIEW":
    case "IN_PROGRESS":
      return "warning";
    default:
      return "default";
  }
}

export default function ApprovalSummaryCard({
  title,
  currentStatus,
  currentStage,
  pendingWith,
  createdBy,
  submittedBy,
  submittedAt,
  completedCount,
  totalCount,
  onOpenHistory,
  historyCount,
}: Props) {
  return (
    <Paper
      variant="outlined"
      sx={{
        p: { xs: 1.5, sm: 2 },
        borderRadius: 2.5,
        bgcolor: "#F8FAFC",
        borderColor: "divider",
      }}
    >
      <Stack spacing={1.25}>
        <Stack
          direction={{ xs: "column", sm: "row" }}
          spacing={1}
          sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}
        >
          <Stack direction="row" spacing={1} useFlexGap sx={{ alignItems: "center", flexWrap: "wrap" }}>
            {title && (
              <Typography variant="subtitle2" sx={{ fontWeight: 700, color: "primary.dark" }}>
                {title}
              </Typography>
            )}
            {currentStatus && (
              <Chip
                size="small"
                color={statusChipColor(currentStatus)}
                label={currentStatus.replaceAll("_", " ")}
                sx={{ fontWeight: 700 }}
              />
            )}
            {totalCount > 0 && (
              <Chip
                size="small"
                variant="outlined"
                label={`${completedCount} of ${totalCount} completed`}
              />
            )}
          </Stack>
          {onOpenHistory && (
            <Button
              size="small"
              variant="outlined"
              onClick={onOpenHistory}
              sx={{ alignSelf: { xs: "flex-start", sm: "auto" }, whiteSpace: "nowrap" }}
            >
              View Approval History{typeof historyCount === "number" ? ` (${historyCount})` : ""}
            </Button>
          )}
        </Stack>

        <Box
          sx={{
            display: "grid",
            gap: 1,
            gridTemplateColumns: {
              xs: "1fr 1fr",
              md: "repeat(4, minmax(0, 1fr))",
            },
          }}
        >
          <Box sx={{ minWidth: 0 }}>
            <Typography variant="caption" color="text.secondary" sx={{ display: "block", fontWeight: 600 }}>
              Created By
            </Typography>
            <Typography variant="body2" noWrap sx={{ fontWeight: 600 }}>
              {createdBy?.name ?? "—"}
            </Typography>
            {createdBy?.roleLabel && createdBy.roleLabel !== "—" && (
              <Typography variant="caption" color="text.secondary" noWrap sx={{ display: "block" }}>
                {createdBy.roleLabel}
              </Typography>
            )}
          </Box>

          <Box sx={{ minWidth: 0 }}>
            <Typography variant="caption" color="text.secondary" sx={{ display: "block", fontWeight: 600 }}>
              Submitted By
            </Typography>
            <Typography variant="body2" noWrap sx={{ fontWeight: 600 }}>
              {submittedBy?.name ?? "—"}
            </Typography>
            {(submittedBy?.roleLabel || submittedAt) && (
              <Typography variant="caption" color="text.secondary" noWrap sx={{ display: "block" }}>
                {[submittedBy?.roleLabel !== "—" ? submittedBy?.roleLabel : "", formatDate(submittedAt)]
                  .filter(Boolean)
                  .join(" · ")}
              </Typography>
            )}
          </Box>

          <Box sx={{ minWidth: 0 }}>
            <Typography variant="caption" color="text.secondary" sx={{ display: "block", fontWeight: 600 }}>
              Current Stage
            </Typography>
            <Typography variant="body2" noWrap sx={{ fontWeight: 600 }}>
              {currentStage ? currentStage.replaceAll("_", " ") : "—"}
            </Typography>
          </Box>

          <Box sx={{ minWidth: 0 }}>
            <Typography variant="caption" color="text.secondary" sx={{ display: "block", fontWeight: 600 }}>
              Pending With
            </Typography>
            <Typography variant="body2" noWrap sx={{ fontWeight: 600 }}>
              {pendingWith || "—"}
            </Typography>
          </Box>
        </Box>
      </Stack>
    </Paper>
  );
}
