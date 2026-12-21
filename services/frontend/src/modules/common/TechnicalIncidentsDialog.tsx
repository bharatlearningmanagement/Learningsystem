import { useEffect, useState } from "react";
import {
  Alert, Box, Button, Dialog, DialogContent, DialogTitle, MenuItem, Stack, TextField, Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";

type Incident = {
  id: string; candidateId: string; attemptId: string; description: string;
  status: string; createdAt: string; version: number;
};
type History = {
  id: string; actorId: string; action: string; notes: string | null; occurredAt: string;
};

export default function TechnicalIncidentsDialog({ examId, examName, onClose }: {
  examId: string; examName: string; onClose: () => void;
}) {
  const [items, setItems] = useState<Incident[]>([]);
  const [page, setPage] = useState(0);
  const [selected, setSelected] = useState<Incident | null>(null);
  const [history, setHistory] = useState<History[]>([]);
  const [status, setStatus] = useState("");
  const [notes, setNotes] = useState("");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);
  const [refresh, setRefresh] = useState(0);
  const base = `/v1/exams/${examId}/incidents`;

  useEffect(() => {
    let active = true;
    api.get<Incident[]>(base, { params: { page, size: 50 } })
      .then(({ data }) => { if (active) setItems(data); })
      .catch((reason: ApiError) => { if (active) setError(reason.message || "Reports could not be loaded."); });
    return () => { active = false; };
  }, [base, page, refresh]);

  useEffect(() => {
    let active = true;
    if (selected) {
      api.get<History[]>(`${base}/${selected.id}/history`, { params: { page: 0, size: 100 } })
        .then(({ data }) => { if (active) setHistory(data); })
        .catch((reason: ApiError) => { if (active) setError(reason.message || "History could not be loaded."); });
    }
    return () => { active = false; };
  }, [base, selected]);

  function select(item: Incident) {
    setSelected(item); setStatus(""); setNotes(""); setHistory([]); setError("");
  }

  async function review() {
    if (!selected || !status || !notes.trim() || busy) return;
    setBusy(true); setError("");
    try {
      const { data } = await api.post<Incident>(`${base}/${selected.id}/review`, {
        version: selected.version, status, notes: notes.trim(),
      });
      setSelected(data); setStatus(""); setNotes("");
      setRefresh((value) => value + 1);
    } catch (reason) { setError((reason as ApiError).message || "The review could not be saved. Reload the report and retry."); }
    finally { setBusy(false); }
  }

  const options = selected?.status === "OPEN" || selected?.status === "NEEDS_MORE_INFORMATION"
    ? ["UNDER_REVIEW"] : selected?.status === "UNDER_REVIEW"
      ? ["NEEDS_MORE_INFORMATION", "DISMISSED", "RESOLVED"] : [];

  return <Dialog open onClose={onClose} fullWidth maxWidth="md" aria-labelledby="incident-dialog-title">
    <DialogTitle id="incident-dialog-title">Technical issue reports — {examName}</DialogTitle>
    <DialogContent>
      <Stack spacing={2} sx={{ mt: 1 }}>
        <Alert severity="info">Candidate-reported technical issues are not evidence of misconduct. Only administrators can review these reports.</Alert>
        {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
        {items.length === 0 && <Typography>No reports on this page.</Typography>}
        {items.map((item) => <Box key={item.id} sx={{ border: 1, borderColor: "divider", borderRadius: 2, p: 2 }}>
          <Typography>{item.description}</Typography>
          <Typography variant="body2" color="text.secondary">
            Candidate {item.candidateId} · Attempt {item.attemptId} · {item.status.replaceAll("_", " ")} · {new Date(item.createdAt).toLocaleString()}
          </Typography>
          <Button onClick={() => select(item)}>Review report</Button>
        </Box>)}
        <Stack direction="row" spacing={1}>
          <Button disabled={page === 0} onClick={() => setPage((value) => value - 1)}>Previous</Button>
          <Typography sx={{ alignSelf: "center" }}>Page {page + 1}</Typography>
          <Button disabled={items.length < 50} onClick={() => setPage((value) => value + 1)}>Next</Button>
          <Button onClick={() => setRefresh((value) => value + 1)}>Refresh</Button>
        </Stack>
        {selected && <Box component="section" aria-label="Review selected report">
          <Typography variant="h6">Review report {selected.id}</Typography>
          <Typography>Status: {selected.status.replaceAll("_", " ")}</Typography>
          <Typography variant="subtitle2" sx={{ mt: 1 }}>Review history (first 100 entries)</Typography>
          {history.map((entry) => <Typography key={entry.id} variant="body2">
            {new Date(entry.occurredAt).toLocaleString()} · {entry.action.replaceAll("_", " ")} · {entry.actorId}
            {entry.notes ? ` · ${entry.notes}` : ""}
          </Typography>)}
          {options.length > 0 && <Stack spacing={1.5} sx={{ mt: 2 }}>
            <TextField select label="Review action" value={status} onChange={(event) => setStatus(event.target.value)}>
              {options.map((option) => <MenuItem key={option} value={option}>{option.replaceAll("_", " ")}</MenuItem>)}
            </TextField>
            <TextField label="Review notes" multiline minRows={2} value={notes}
              onChange={(event) => setNotes(event.target.value)} slotProps={{ htmlInput: { maxLength: 2000 } }} />
            <Button variant="contained" onClick={() => void review()} disabled={busy || !status || !notes.trim()}>
              {busy ? "Saving…" : "Save review"}
            </Button>
          </Stack>}
        </Box>}
        <Button onClick={onClose}>Close</Button>
      </Stack>
    </DialogContent>
  </Dialog>;
}
