import { Box, Chip, Paper, Stack, Typography } from "@mui/material";
import { iimtuDisplayName } from "../../shared/brandConfig";
import type { ResolvedActor } from "../../shared/useUserDirectory";

export type OwnershipEntry = {
  actor: ResolvedActor | null;
  timestamp?: string | null;
  comments?: string | null;
  label?: string;
};

type Props = {
  title?: string;
  createdBy?: OwnershipEntry;
  submittedBy?: OwnershipEntry;
  reviewedBy?: OwnershipEntry;
  approvedBy?: OwnershipEntry;
  departmentName?: string | null;
  universityName?: string | null;
  currentStatus?: string | null;
  currentStage?: string | null;
  pendingWith?: string | null;
  lastAction?: {
    action: string;
    performedBy: ResolvedActor | null;
    timestamp?: string | null;
    comments?: string | null;
  } | null;
  compact?: boolean;
};

function formatDate(iso?: string | null): string {
  if (!iso) return "—";
  const d = new Date(iso);
  return Number.isNaN(d.getTime()) ? iso : d.toLocaleString();
}

function ActorCell({ heading, entry }: { heading: string; entry?: OwnershipEntry }) {
  if (!entry?.actor) return null;
  return (
    <Box
      sx={{
        p: 1.5,
        borderRadius: 2,
        border: "1px solid",
        borderColor: "divider",
        bgcolor: "#F8FAFC",
      }}
    >
      <Typography variant="overline" sx={{ color: "text.secondary", fontWeight: 700, letterSpacing: ".06em" }}>
        {heading}
      </Typography>
      <Typography variant="body2" sx={{ fontWeight: 700 }}>
        {entry.actor.name}
      </Typography>
      {entry.actor.email && (
        <Typography variant="caption" color="text.secondary" sx={{ display: "block" }}>
          {entry.actor.email}
        </Typography>
      )}
      <Stack direction="row" spacing={0.75} sx={{ mt: 0.5, alignItems: "center", flexWrap: "wrap" }}>
        {entry.actor.roleLabel && entry.actor.roleLabel !== "—" && (
          <Chip size="small" variant="outlined" label={entry.actor.roleLabel} />
        )}
        {entry.timestamp && (
          <Typography variant="caption" color="text.secondary">
            {formatDate(entry.timestamp)}
          </Typography>
        )}
      </Stack>
      {entry.comments && (
        <Typography variant="caption" sx={{ display: "block", mt: 0.5, fontStyle: "italic", color: "text.secondary" }}>
          &ldquo;{entry.comments}&rdquo;
        </Typography>
      )}
    </Box>
  );
}

/**
 * Reusable ownership & accountability panel displaying separate Created By,
 * Submitted By, Reviewed By, Approved By, Pending With, and Last Action details.
 */
export default function RecordOwnershipDetails({
  title = "Record Ownership & Approval Details",
  createdBy,
  submittedBy,
  reviewedBy,
  approvedBy,
  departmentName,
  universityName,
  currentStatus,
  currentStage,
  pendingWith,
  lastAction,
  compact = false,
}: Props) {
  const hasAny = Boolean(
    createdBy?.actor || submittedBy?.actor || reviewedBy?.actor || approvedBy?.actor || lastAction,
  );
  if (!hasAny) return null;

  return (
    <Paper
      variant="outlined"
      sx={{
        p: compact ? 1.5 : 2,
        borderRadius: 2.5,
        bgcolor: "background.paper",
        borderColor: "divider",
      }}
    >
      <Stack spacing={1.25}>
        <Stack
          direction={{ xs: "column", sm: "row" }}
          spacing={1}
          sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}
        >
          <Typography variant="subtitle2" sx={{ fontWeight: 700, color: "primary.dark" }}>
            {title}
          </Typography>
          <Stack direction="row" spacing={0.75} sx={{ flexWrap: "wrap" }}>
            {universityName && <Chip size="small" variant="outlined" label={iimtuDisplayName(universityName)} />}
            {departmentName && <Chip size="small" variant="outlined" label={`Dept: ${departmentName}`} />}
            {currentStage && <Chip size="small" color="info" label={currentStage.replaceAll("_", " ")} />}
            {currentStatus && (
              <Chip
                size="small"
                color={
                  currentStatus === "APPROVED" || currentStatus === "PUBLISHED"
                    ? "success"
                    : currentStatus === "REJECTED" || currentStatus === "CANCELLED"
                      ? "error"
                      : "warning"
                }
                label={currentStatus.replaceAll("_", " ")}
              />
            )}
          </Stack>
        </Stack>

        <Box
          sx={{
            display: "grid",
            gap: 1.25,
            gridTemplateColumns: {
              xs: "1fr",
              sm: compact ? "1fr 1fr" : "repeat(auto-fit, minmax(210px, 1fr))",
            },
          }}
        >
          <ActorCell heading="Created By" entry={createdBy} />
          <ActorCell heading="Submitted By" entry={submittedBy} />
          <ActorCell heading="Reviewed By" entry={reviewedBy} />
          <ActorCell heading="Approved By" entry={approvedBy} />
        </Box>

        {(pendingWith || lastAction) && (
          <Stack
            direction={{ xs: "column", sm: "row" }}
            spacing={1.5}
            sx={{
              pt: 0.75,
              borderTop: "1px dashed",
              borderColor: "divider",
              justifyContent: "space-between",
            }}
          >
            {pendingWith && (
              <Typography variant="caption" color="text.secondary">
                <strong>Pending With:</strong> {pendingWith}
              </Typography>
            )}
            {lastAction && (
              <Typography variant="caption" color="text.secondary">
                <strong>Last Action:</strong> {lastAction.action.replaceAll("_", " ")}
                {lastAction.performedBy ? ` by ${lastAction.performedBy.name}` : ""}
                {lastAction.timestamp ? ` · ${formatDate(lastAction.timestamp)}` : ""}
                {lastAction.comments ? ` — "${lastAction.comments}"` : ""}
              </Typography>
            )}
          </Stack>
        )}
      </Stack>
    </Paper>
  );
}
