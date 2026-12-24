import { useCallback, useEffect, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Container,
  MenuItem,
  Paper,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import PageGuideCard from "./PageGuideCard";

type Workflow = {
  id: string;
  entityType: string;
  entityId: string;
  currentStage: string;
  status: string;
  submittedBy: string;
  submittedAt: string;
  decidedBy: string | null;
  decidedAt: string | null;
  version: number;
};

type WorkflowHistory = {
  id: string;
  fromStage: string | null;
  toStage: string;
  action: string;
  actorId: string;
  actorRole: string | null;
  remarks: string | null;
  occurredAt: string;
};

const ENTITY_TYPES = ["QUESTION", "QUESTION_PAPER", "EXAMINATION", "ASSESSMENT_SCHEME", "ENROLMENT"];

const sectionSx = {
  p: { xs: 2, sm: 3 },
  bgcolor: "background.paper",
  border: 1,
  borderColor: "divider",
  borderRadius: 3,
  boxShadow: "0 4px 18px rgba(30,41,59,.045)",
};

export default function ApprovalWorkflowsPage() {
  const [workflows, setWorkflows] = useState<Workflow[]>([]);
  const [filterType, setFilterType] = useState("");
  const [filterStatus, setFilterStatus] = useState("");
  const [selected, setSelected] = useState<Workflow | null>(null);
  const [history, setHistory] = useState<WorkflowHistory[]>([]);

  const [submitType, setSubmitType] = useState("QUESTION_PAPER");
  const [submitEntityId, setSubmitEntityId] = useState("");
  const [submitRemarks, setSubmitRemarks] = useState("");
  const [remarks, setRemarks] = useState("");

  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const { data } = await api.get<Workflow[]>("/v1/academic/approvals", {
        params: {
          entityType: filterType || undefined,
          status: filterStatus || undefined,
        },
      });
      setWorkflows(data);
    } catch (reason) {
      setError((reason as ApiError).message || "Approval queue could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, [filterType, filterStatus]);

  useEffect(() => {
    void load();
  }, [load]);

  const inspect = async (wf: Workflow) => {
    setSelected(wf);
    setRemarks("");
    try {
      const { data } = await api.get<WorkflowHistory[]>(`/v1/academic/approvals/${wf.id}/history`);
      setHistory(data);
    } catch (reason) {
      setError((reason as ApiError).message || "History could not be loaded.");
    }
  };

  const submitNew = async () => {
    if (!submitEntityId.trim()) {
      setError("Enter the entity UUID to submit for approval.");
      return;
    }
    setBusy(true); setError(""); setSuccess("");
    try {
      await api.post("/v1/academic/approvals", {
        entityType: submitType,
        entityId: submitEntityId.trim(),
        remarks: submitRemarks.trim() || null,
      });
      setSubmitEntityId(""); setSubmitRemarks("");
      setSuccess("Submitted for multi-stage approval.");
      await load();
    } catch (reason) {
      setError((reason as ApiError).message || "Could not submit workflow.");
    } finally { setBusy(false); }
  };

  const transition = async (action: "REVIEWED" | "APPROVED" | "RETURNED" | "REJECTED") => {
    if (!selected) return;
    if (action === "REJECTED" && !remarks.trim()) {
      setError("Remarks are required when rejecting.");
      return;
    }
    setBusy(true); setError(""); setSuccess("");
    try {
      const { data } = await api.post<Workflow>(`/v1/academic/approvals/${selected.id}/transition`, {
        version: selected.version,
        action,
        remarks: remarks.trim() || null,
      });
      setSuccess(`Workflow moved to ${data.currentStage} (${data.status}).`);
      await load();
      await inspect(data);
    } catch (reason) {
      setError((reason as ApiError).message || "Could not transition workflow.");
    } finally { setBusy(false); }
  };

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Stack spacing={3}>
        <Box sx={{
          p: { xs: 2.5, sm: 3.5 }, borderRadius: 4, border: "1px solid #D9E6F1",
          background: "linear-gradient(112deg, #E6F0F9, #F2F7FC 58%, #E6F4F1)",
        }}>
          <Typography variant="overline" sx={{ color: "secondary.dark", fontWeight: 700, letterSpacing: ".08em" }}>
            Multi-Stage Governance
          </Typography>
          <Typography variant="h4" component="h1">Approval Workflows</Typography>
          <Typography color="text.secondary" sx={{ mt: 0.75 }}>
            Faculty → Department Review → Exam Controller Review → University Admin Approval → Published, with append-only audit history.
          </Typography>
        </Box>

        <PageGuideCard
          title="How Approval Workflows Work & Who Can Approve"
          purpose="Review, return for changes, reject (with mandatory remarks), or approve examinations, question papers, blueprints, and academic records."
          rules="Self-approval is strictly prohibited. Workflows progress through Department Review → Exam Controller Review → University Admin Approval."
          approvers="Department Admin, Exam Controller, or University Admin (independent of the submitter)."
        />
        {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
        {success && <Alert severity="success" onClose={() => setSuccess("")}>{success}</Alert>}

        <Paper sx={sectionSx}>
          <Typography variant="h6" sx={{ mb: 2 }}>Submit item for approval</Typography>
          <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "center" } }}>
            <TextField select label="Entity type" value={submitType} sx={{ minWidth: 200 }}
              onChange={(e) => setSubmitType(e.target.value)}>
              {ENTITY_TYPES.map((t) => <MenuItem key={t} value={t}>{t}</MenuItem>)}
            </TextField>
            <TextField fullWidth label="Entity UUID" value={submitEntityId}
              onChange={(e) => setSubmitEntityId(e.target.value)} />
            <TextField fullWidth label="Remarks (optional)" value={submitRemarks}
              onChange={(e) => setSubmitRemarks(e.target.value)} />
            <Button variant="contained" disabled={busy} onClick={() => void submitNew()}>Submit</Button>
          </Stack>
        </Paper>

        <Paper sx={sectionSx}>
          <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ mb: 2, alignItems: { sm: "center" } }}>
            <Typography variant="h6" sx={{ flexGrow: 1 }}>Approval queue</Typography>
            <TextField select size="small" label="Entity type" value={filterType} sx={{ minWidth: 180 }}
              onChange={(e) => setFilterType(e.target.value)}>
              <MenuItem value="">All</MenuItem>
              {ENTITY_TYPES.map((t) => <MenuItem key={t} value={t}>{t}</MenuItem>)}
            </TextField>
            <TextField select size="small" label="Status" value={filterStatus} sx={{ minWidth: 150 }}
              onChange={(e) => setFilterStatus(e.target.value)}>
              <MenuItem value="">All</MenuItem>
              {["PENDING", "IN_REVIEW", "APPROVED", "RETURNED", "REJECTED"].map((s) => (
                <MenuItem key={s} value={s}>{s}</MenuItem>
              ))}
            </TextField>
          </Stack>

          {loading ? <CircularProgress size={28} /> : workflows.length === 0 ? (
            <Typography color="text.secondary">No approval workflows found.</Typography>
          ) : (
            <Stack spacing={1.25}>
              {workflows.map((wf) => (
                <Box key={wf.id} sx={{
                  p: 1.75, border: 1, borderRadius: 2,
                  borderColor: selected?.id === wf.id ? "primary.main" : "divider",
                }}>
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={1}
                    sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}>
                    <Box sx={{ overflowWrap: "anywhere" }}>
                      <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                        <Chip size="small" label={wf.entityType} variant="outlined" />
                        <Chip size="small" color="info" label={wf.currentStage} />
                        <Chip size="small" label={wf.status}
                          color={wf.status === "APPROVED" ? "success" : wf.status === "REJECTED" ? "error" : "warning"} />
                      </Stack>
                      <Typography variant="caption" color="text.secondary">
                        Entity: {wf.entityId} · Submitted {new Date(wf.submittedAt).toLocaleString()}
                      </Typography>
                    </Box>
                    <Button size="small" onClick={() => void inspect(wf)}>Review & history</Button>
                  </Stack>
                </Box>
              ))}
            </Stack>
          )}
        </Paper>

        {selected && (
          <Paper sx={sectionSx}>
            <Stack spacing={2}>
              <Typography variant="h6">
                {selected.entityType} — {selected.currentStage} ({selected.status})
              </Typography>
              {["PENDING", "IN_REVIEW", "RETURNED"].includes(selected.status) && (
                <>
                  <TextField fullWidth multiline minRows={2} label="Review remarks (required for reject)"
                    value={remarks} onChange={(e) => setRemarks(e.target.value)} />
                  <Stack direction="row" spacing={1} sx={{ flexWrap: "wrap" }}>
                    {(selected.currentStage === "DEPARTMENT_REVIEW" || selected.currentStage === "EXAM_CONTROLLER_REVIEW") && (
                      <Button variant="contained" disabled={busy} onClick={() => void transition("REVIEWED")}>
                        Advance review
                      </Button>
                    )}
                    <Button variant="contained" color="success" disabled={busy} onClick={() => void transition("APPROVED")}>
                      Approve & publish
                    </Button>
                    <Button variant="outlined" color="warning" disabled={busy} onClick={() => void transition("RETURNED")}>
                      Return
                    </Button>
                    <Button variant="outlined" color="error" disabled={busy} onClick={() => void transition("REJECTED")}>
                      Reject
                    </Button>
                  </Stack>
                </>
              )}
              <Typography variant="subtitle1">Transition history</Typography>
              {history.map((h) => (
                <Box key={h.id} sx={{ p: 1.5, border: 1, borderColor: "divider", borderRadius: 2 }}>
                  <Typography variant="body2">
                    <strong>{h.action}</strong>: {h.fromStage ?? "START"} → {h.toStage}
                    {h.actorRole ? ` (${h.actorRole})` : ""}
                  </Typography>
                  <Typography variant="caption" color="text.secondary">
                    {new Date(h.occurredAt).toLocaleString()}{h.remarks ? ` · ${h.remarks}` : ""}
                  </Typography>
                </Box>
              ))}
            </Stack>
          </Paper>
        )}
      </Stack>
    </Container>
  );
}
