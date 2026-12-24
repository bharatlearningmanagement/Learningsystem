import { useEffect, useMemo, useRef, useState } from "react";
import { Box, Button, Chip, Tooltip, Typography } from "@mui/material";
import type { TimelineStepStatus, WorkflowTimelineStep } from "./WorkflowTimeline";

type Props = {
  steps: WorkflowTimelineStep[];
  collapseThreshold?: number;
};

const INDICATOR: Record<
  TimelineStepStatus,
  { symbol: string; color: string; bg: string; border: string; label: string }
> = {
  COMPLETED: {
    symbol: "✓",
    color: "#166534",
    bg: "#DCFCE7",
    border: "#86EFAC",
    label: "Completed",
  },
  IN_PROGRESS: {
    symbol: "●",
    color: "#92400E",
    bg: "#FEF3C7",
    border: "#FCD34D",
    label: "In Progress",
  },
  PENDING: {
    symbol: "●",
    color: "#92400E",
    bg: "#FEF3C7",
    border: "#FCD34D",
    label: "Pending",
  },
  RETURNED: {
    symbol: "↩",
    color: "#9A3412",
    bg: "#FFEDD5",
    border: "#FDBA74",
    label: "Returned",
  },
  REJECTED: {
    symbol: "✕",
    color: "#991B1B",
    bg: "#FEE2E2",
    border: "#FCA5A5",
    label: "Rejected",
  },
  CANCELLED: {
    symbol: "✕",
    color: "#991B1B",
    bg: "#FEE2E2",
    border: "#FCA5A5",
    label: "Cancelled",
  },
  SKIPPED: {
    symbol: "–",
    color: "#475569",
    bg: "#F1F5F9",
    border: "#CBD5E1",
    label: "Skipped",
  },
  NOT_STARTED: {
    symbol: "○",
    color: "#64748B",
    bg: "#F8FAFC",
    border: "#E2E8F0",
    label: "Not Started",
  },
};

function findFocusIndex(steps: WorkflowTimelineStep[]): number {
  const active = steps.findIndex(
    (s) => s.status === "IN_PROGRESS" || s.status === "PENDING",
  );
  if (active >= 0) return active;
  const rejected = steps.findIndex(
    (s) => s.status === "REJECTED" || s.status === "RETURNED" || s.status === "CANCELLED",
  );
  if (rejected >= 0) return rejected;
  for (let i = steps.length - 1; i >= 0; i--) {
    if (steps[i].status === "COMPLETED") return i;
  }
  return 0;
}

/**
 * Compact horizontal approval progress tracker with:
 * - Automatic current-stage focus (scrolls tracker container only, respects reduced motion)
 * - Smart stage grouping for long workflows (> collapseThreshold stages)
 * - Accessible symbols + text status labels (never color-only)
 */
export default function ApprovalProgressTracker({
  steps,
  collapseThreshold = 5,
}: Props) {
  const [showAll, setShowAll] = useState(false);
  const containerRef = useRef<HTMLDivElement | null>(null);
  const activeRef = useRef<HTMLDivElement | null>(null);

  const focusIndex = useMemo(() => findFocusIndex(steps), [steps]);
  const shouldCollapse = !showAll && steps.length > collapseThreshold;

  const grouped = useMemo(() => {
    if (!shouldCollapse) {
      return { beforeCount: 0, visible: steps, afterCount: 0 };
    }
    const start = Math.max(0, focusIndex - 1);
    const end = Math.min(steps.length, focusIndex + 2);
    return {
      beforeCount: start,
      visible: steps.slice(start, end),
      afterCount: steps.length - end,
    };
  }, [steps, focusIndex, shouldCollapse]);

  useEffect(() => {
    const container = containerRef.current;
    const node = activeRef.current;
    if (!container || !node) return;
    const prefersReduced =
      typeof window !== "undefined" &&
      window.matchMedia?.("(prefers-reduced-motion: reduce)").matches;
    const targetLeft =
      node.offsetLeft - container.clientWidth / 2 + node.clientWidth / 2;
    container.scrollTo({
      left: Math.max(0, targetLeft),
      behavior: prefersReduced ? "auto" : "smooth",
    });
  }, [focusIndex, showAll, steps.length]);

  if (steps.length === 0) return null;

  return (
    <Box>
      <Box
        ref={containerRef}
        role="list"
        aria-label="Approval progress stages"
        sx={{
          display: "flex",
          alignItems: "center",
          gap: 1,
          overflowX: "auto",
          py: 0.75,
          px: 0.25,
        }}
      >
        {grouped.beforeCount > 0 && (
          <>
            <Chip
              size="small"
              color="success"
              variant="outlined"
              label={`✓ ${grouped.beforeCount} Completed`}
              onClick={() => setShowAll(true)}
              sx={{ flexShrink: 0, fontWeight: 600 }}
            />
            <Typography aria-hidden="true" color="text.secondary" sx={{ flexShrink: 0 }}>
              →
            </Typography>
          </>
        )}

        {grouped.visible.map((step, idx) => {
          const globalIndex = grouped.beforeCount + idx;
          const isFocused = globalIndex === focusIndex;
          const ind = INDICATOR[step.status];
          const tipText = [
            `Step ${step.stepNumber}: ${step.stepName}`,
            `Status: ${ind.label}`,
            step.performedByName ? `By: ${step.performedByName}` : step.assignedRole ? `Role: ${step.assignedRole}` : "",
            step.comments ? `Comments: ${step.comments}` : "",
          ]
            .filter(Boolean)
            .join(" · ");

          return (
            <Box
              key={`${step.stepNumber}-${step.stepName}-${globalIndex}`}
              role="listitem"
              sx={{ display: "flex", alignItems: "center", gap: 1, flexShrink: 0 }}
            >
              <Tooltip title={tipText}>
                <Box
                  ref={isFocused ? activeRef : undefined}
                  tabIndex={0}
                  aria-current={isFocused ? "step" : undefined}
                  sx={{
                    display: "flex",
                    alignItems: "center",
                    gap: 0.75,
                    px: 1.25,
                    py: 0.75,
                    borderRadius: 2,
                    border: isFocused ? "2px solid" : "1px solid",
                    borderColor: isFocused ? ind.color : ind.border,
                    bgcolor: ind.bg,
                    color: ind.color,
                    outline: "none",
                    boxShadow: isFocused ? `0 0 0 3px ${ind.border}66` : "none",
                    "&:focus-visible": {
                      boxShadow: `0 0 0 3px ${ind.color}44`,
                    },
                  }}
                >
                  <Box component="span" aria-hidden="true" sx={{ fontWeight: 800, fontSize: 13 }}>
                    {ind.symbol}
                  </Box>
                  <Box>
                    <Typography
                      variant="caption"
                      sx={{ display: "block", fontWeight: 700, lineHeight: 1.15, whiteSpace: "nowrap" }}
                    >
                      {step.stepName}
                    </Typography>
                    <Typography
                      variant="caption"
                      sx={{ display: "block", fontSize: 10.5, opacity: 0.85, lineHeight: 1.15, whiteSpace: "nowrap" }}
                    >
                      {ind.label}
                    </Typography>
                  </Box>
                </Box>
              </Tooltip>
              {idx < grouped.visible.length - 1 && (
                <Typography aria-hidden="true" color="text.secondary" sx={{ flexShrink: 0 }}>
                  →
                </Typography>
              )}
            </Box>
          );
        })}

        {grouped.afterCount > 0 && (
          <>
            <Typography aria-hidden="true" color="text.secondary" sx={{ flexShrink: 0 }}>
              →
            </Typography>
            <Chip
              size="small"
              variant="outlined"
              label={`${grouped.afterCount} Remaining`}
              onClick={() => setShowAll(true)}
              sx={{ flexShrink: 0, fontWeight: 600 }}
            />
          </>
        )}
      </Box>

      {steps.length > collapseThreshold && (
        <Button
          size="small"
          variant="text"
          onClick={() => setShowAll((prev) => !prev)}
          sx={{ mt: 0.25, px: 0.5, fontSize: 12 }}
        >
          {showAll ? "Compact view" : `View all ${steps.length} stages`}
        </Button>
      )}
    </Box>
  );
}
