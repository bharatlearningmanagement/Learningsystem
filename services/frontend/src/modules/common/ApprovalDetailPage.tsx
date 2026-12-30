import { useEffect, useState } from "react";
import { useNavigate, useParams } from "react-router-dom";
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  Container,
  Divider,
  Paper,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";

type Workflow = {
  id: string;
  entityType: string;
  entityId: string;
  currentStage: string;
  status: string;
  submittedBy: string;
  submittedAt: string;
  decidedBy?: string | null;
  decidedAt?: string | null;
  version: number;
};

type HistoryRow = {
  id: string;
  fromStage?: string | null;
  toStage: string;
  action: string;
  actorId: string;
  actorRole?: string | null;
  remarks?: string | null;
  occurredAt: string;
};

export default function ApprovalDetailPage() {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();

  const [workflow, setWorkflow] = useState<Workflow | null>(null);
  const [history, setHistory] = useState<HistoryRow[]>([]);
  const [remarks, setRemarks] = useState("");
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [success, setSuccess] = useState<string | null>(null);

  async function load() {
    if (!id) return;
    setLoading(true);
    setError(null);
    try {
      const [listRes, histRes] = await Promise.all([
        api.get<Workflow[]>("/v1/role-management/approvals"),
        api.get<HistoryRow[]>(`/v1/role-management/approvals/${id}/history`),
      ]);
      const found = (listRes.data ?? []).find((w) => w.id === id) ?? null;
      setWorkflow(found);
      setHistory(histRes.data ?? []);
    } catch (err) {
      const apiErr = err as ApiError;
      setError(apiErr.message || "Failed to load approval workflow");
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    void load();
  }, [id]);

  async function submitAction(action: "REVIEWED" | "APPROVED" | "REJECTED" | "RETURNED") {
    if (!workflow) return;
    if (action === "REJECTED" && !remarks.trim()) {
      setError("Remarks are required when rejecting.");
      return;
    }
    setBusy(true);
    setError(null);
    setSuccess(null);
    try {
      const { data } = await api.post<Workflow>(
        `/v1/role-management/approvals/${workflow.id}/transition`,
        { version: workflow.version, action, remarks: remarks.trim() || null }
      );
      setWorkflow(data);
      setRemarks("");
      setSuccess(`Workflow updated to ${data.status} (${data.currentStage}).`);
      await load();
    } catch (err) {
      const apiErr = err as ApiError;
      setError(apiErr.message || "Action failed");
    } finally {
      setBusy(false);
    }
  }

  if (loading) {
    return (
      <Box sx={{ display: "flex", justifyContent: "center", py: 6 }}>
        <CircularProgress />
      </Box>
    );
  }

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Button onClick={() => navigate("/admin/approvals")} sx={{ mb: 2 }}>
        ← Back to Approvals
      </Button>
      <Paper sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3 }}>
        <Typography variant="h5" sx={{ fontWeight: 700 }} gutterBottom>
          Approval Request Detail
        </Typography>
        {error && <Alert severity="error" sx={{ mb: 2 }}>{error}</Alert>}
        {success && <Alert severity="success" sx={{ mb: 2 }}>{success}</Alert>}

        {!workflow ? (
          <Alert severity="info">Approval workflow not found.</Alert>
        ) : (
          <Stack spacing={3}>
            <Stack direction="row" spacing={1.5} sx={{ alignItems: "center", flexWrap: "wrap" }}>
              <Chip label={workflow.entityType} color="primary" />
              <Chip label={workflow.status} variant="outlined" />
              <Chip label={`Stage: ${workflow.currentStage}`} variant="outlined" />
            </Stack>
            <Typography variant="body2" color="text.secondary">
              Entity ID: {workflow.entityId} | Submitted By: {workflow.submittedBy}
            </Typography>

            <Divider />

            <Stack spacing={2}>
              <TextField
                label="Remarks / Decision Notes"
                value={remarks}
                onChange={(e) => setRemarks(e.target.value)}
                multiline
                minRows={3}
                helperText="Required when rejecting."
              />
              <Stack direction="row" spacing={1.5} sx={{ flexWrap: "wrap" }}>
                <Button
                  variant="outlined"
                  disabled={busy}
                  onClick={() => submitAction("REVIEWED")}
                >
                  Advance Review
                </Button>
                <Button
                  variant="contained"
                  color="success"
                  disabled={busy}
                  onClick={() => submitAction("APPROVED")}
                >
                  Approve
                </Button>
                <Button
                  variant="outlined"
                  color="warning"
                  disabled={busy}
                  onClick={() => submitAction("RETURNED")}
                >
                  Return
                </Button>
                <Button
                  variant="contained"
                  color="error"
                  disabled={busy}
                  onClick={() => submitAction("REJECTED")}
                >
                  Reject
                </Button>
              </Stack>
            </Stack>

            <Divider />

            <Box>
              <Typography variant="h6" sx={{ fontWeight: 600 }} gutterBottom>
                History
              </Typography>
              <Stack spacing={1.5}>
                {history.map((h) => (
                  <Paper key={h.id} variant="outlined" sx={{ p: 2 }}>
                    <Typography variant="subtitle2" sx={{ fontWeight: 700 }}>
                      {h.action}: {h.fromStage ?? "—"} → {h.toStage}
                    </Typography>
                    <Typography variant="caption" color="text.secondary">
                      Actor: {h.actorRole ?? "USER"} ({h.actorId}) •{" "}
                      {new Date(h.occurredAt).toLocaleString()}
                    </Typography>
                    {h.remarks && (
                      <Typography variant="body2" sx={{ mt: 0.5 }}>
                        {h.remarks}
                      </Typography>
                    )}
                  </Paper>
                ))}
              </Stack>
            </Box>
          </Stack>
        )}
      </Paper>
    </Container>
  );
}
