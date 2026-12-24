import { useMemo, useState } from "react";
import {
  Box,
  Button,
  Chip,
  Collapse,
  Divider,
  Drawer,
  MenuItem,
  Stack,
  TextField,
  Typography,
  useMediaQuery,
  useTheme,
} from "@mui/material";
import type { WorkflowTimelineStep } from "./WorkflowTimeline";

type Props = {
  open: boolean;
  onClose: () => void;
  title?: string;
  steps: WorkflowTimelineStep[];
};

const PAGE_STEP = 10;

function formatDate(iso?: string | null): string {
  if (!iso) return "—";
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? iso : d.toLocaleString();
}

function statusColor(status: string): "success" | "warning" | "error" | "default" {
  if (status === "COMPLETED") return "success";
  if (status === "PENDING" || status === "IN_PROGRESS") return "warning";
  if (status === "REJECTED" || status === "RETURNED" || status === "CANCELLED") return "error";
  return "default";
}

/**
 * On-demand Approval History Drawer (right-side on desktop, full-width on mobile).
 * Keeps detailed audit logs out of the main flow while preserving every record,
 * with search, status filter, expandable rows, and Load More pagination.
 */
export default function ApprovalHistoryDrawer({
  open,
  onClose,
  title = "Approval History",
  steps,
}: Props) {
  const theme = useTheme();
  const isMobile = useMediaQuery(theme.breakpoints.down("sm"));

  const [query, setQuery] = useState("");
  const [statusFilter, setStatusFilter] = useState("ALL");
  const [expanded, setExpanded] = useState<number | null>(null);
  const [visibleCount, setVisibleCount] = useState(PAGE_STEP);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return steps
      .slice()
      .reverse()
      .filter((s) => {
        if (statusFilter !== "ALL" && s.status !== statusFilter) return false;
        if (!q) return true;
        return [
          s.stepName,
          s.action,
          s.performedByName,
          s.performedByEmail,
          s.performedByRole,
          s.assignedRole,
          s.comments,
        ]
          .filter(Boolean)
          .join(" ")
          .toLowerCase()
          .includes(q);
      });
  }, [steps, query, statusFilter]);

  const pageItems = filtered.slice(0, visibleCount);

  return (
    <Drawer
      anchor="right"
      open={open}
      onClose={onClose}
      slotProps={{
        paper: {
          sx: {
            width: isMobile ? "100vw" : { sm: 480, md: 540 },
            p: { xs: 2, sm: 3 },
          },
        },
      }}
    >
      <Stack spacing={2} sx={{ height: "100%" }}>
        <Stack direction="row" sx={{ alignItems: "center", justifyContent: "space-between" }}>
          <Box>
            <Typography variant="h6" sx={{ fontWeight: 700 }}>
              {title}
            </Typography>
            <Typography variant="caption" color="text.secondary">
              {filtered.length} record{filtered.length === 1 ? "" : "s"} · Click a row to view full details
            </Typography>
          </Box>
          <Button size="small" variant="outlined" onClick={onClose}>
            Close
          </Button>
        </Stack>

        <Stack direction={{ xs: "column", sm: "row" }} spacing={1}>
          <TextField
            size="small"
            fullWidth
            label="Search actor, action, or comments"
            value={query}
            onChange={(e) => {
              setQuery(e.target.value);
              setVisibleCount(PAGE_STEP);
            }}
          />
          <TextField
            select
            size="small"
            label="Status"
            value={statusFilter}
            sx={{ minWidth: 140 }}
            onChange={(e) => {
              setStatusFilter(e.target.value);
              setVisibleCount(PAGE_STEP);
            }}
          >
            {["ALL", "COMPLETED", "PENDING", "IN_PROGRESS", "RETURNED", "REJECTED", "CANCELLED"].map(
              (st) => (
                <MenuItem key={st} value={st}>
                  {st === "ALL" ? "All statuses" : st.replaceAll("_", " ")}
                </MenuItem>
              ),
            )}
          </TextField>
        </Stack>

        <Divider />

        <Stack spacing={1} sx={{ overflowY: "auto", flexGrow: 1, pr: 0.5 }}>
          {pageItems.length === 0 ? (
            <Typography variant="body2" color="text.secondary" sx={{ py: 3, textAlign: "center" }}>
              No history records match your filter.
            </Typography>
          ) : (
            pageItems.map((step) => {
              const isOpen = expanded === step.stepNumber;
              return (
                <Box
                  key={`${step.stepNumber}-${step.timestamp ?? step.stepName}`}
                  sx={{
                    border: 1,
                    borderColor: isOpen ? "primary.light" : "divider",
                    borderRadius: 2,
                    p: 1.25,
                    bgcolor: isOpen ? "#F8FAFC" : "background.paper",
                    cursor: "pointer",
                  }}
                  onClick={() => setExpanded(isOpen ? null : step.stepNumber)}
                >
                  <Stack
                    direction="row"
                    spacing={1}
                    sx={{ alignItems: "center", justifyContent: "space-between" }}
                  >
                    <Typography variant="body2" sx={{ fontWeight: 700, minWidth: 0 }} noWrap>
                      #{step.stepNumber} · {step.stepName}
                    </Typography>
                    <Chip size="small" color={statusColor(step.status)} label={step.status.replaceAll("_", " ")} />
                  </Stack>
                  <Typography variant="caption" color="text.secondary" sx={{ display: "block", mt: 0.25 }}>
                    {step.performedByName ?? step.assignedRole ?? "—"} · {formatDate(step.timestamp)}
                  </Typography>
                  <Collapse in={isOpen}>
                    <Stack spacing={0.5} sx={{ mt: 1, pt: 1, borderTop: "1px dashed", borderColor: "divider" }}>
                      {step.action && (
                        <Typography variant="caption">
                          <strong>Action:</strong> {step.action.replaceAll("_", " ")}
                        </Typography>
                      )}
                      {step.performedByEmail && (
                        <Typography variant="caption">
                          <strong>Email:</strong> {step.performedByEmail}
                        </Typography>
                      )}
                      {(step.performedByRole || step.assignedRole) && (
                        <Typography variant="caption">
                          <strong>Role:</strong> {step.performedByRole ?? step.assignedRole}
                        </Typography>
                      )}
                      {step.comments && (
                        <Typography variant="caption" sx={{ fontStyle: "italic", color: "text.secondary" }}>
                          <strong>Comments:</strong> &ldquo;{step.comments}&rdquo;
                        </Typography>
                      )}
                    </Stack>
                  </Collapse>
                </Box>
              );
            })
          )}

          {visibleCount < filtered.length && (
            <Button
              size="small"
              variant="outlined"
              onClick={() => setVisibleCount((c) => c + PAGE_STEP)}
              sx={{ alignSelf: "center", mt: 1 }}
            >
              Load more ({filtered.length - visibleCount} remaining)
            </Button>
          )}
        </Stack>
      </Stack>
    </Drawer>
  );
}
