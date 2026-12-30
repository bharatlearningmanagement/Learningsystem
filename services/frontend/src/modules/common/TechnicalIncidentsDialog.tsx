import { useEffect, useState } from "react";
import {
  Alert, Box, Button, MenuItem, Paper, Stack, TextField, Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useUserDirectory } from "../../shared/useUserDirectory";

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
  const { resolveActor } = useUserDirectory();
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

  const formatCandidate = (id: string) => {
    const actor = resolveActor(id);
    if (!actor) return id.slice(0, 8);
    return actor.email ? `${actor.name} (${actor.email})` : actor.name;
  };

  return <Paper variant="outlined" sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, my: 2, borderRadius: 3 }} aria-labelledby="incident-dialog-title">
    <Typography id="incident-dialog-title" variant="h6" sx={{ fontWeight: 700, mb: 2 }}>Technical issue reports — {examName}</Typography>
    <Stack spacing={2}>
        <Alert severity="info">Candidate-reported technical issues are not evidence of misconduct. Authorised proctors and administrators can review these reports.</Alert>
        {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
        {items.length === 0 && <Typography>No reports on this page.</Typography>}
        {items.map((item) => <Box key={item.id} sx={{ border: 1, borderColor: "divider", borderRadius: 2, p: 2 }}>
          <Typography sx={{ fontWeight: 600, mb: 0.5 }}>{item.description}</Typography>
          <Typography variant="body2" color="text.secondary">
            Reported by: <strong>{formatCandidate(item.candidateId)}</strong> · Status: {item.status.replaceAll("_", " ")} · {new Date(item.createdAt).toLocaleString()}
          </Typography>
          <Button size="small" sx={{ mt: 1 }} onClick={() => select(item)}>Review report</Button>
        </Box>)}
        <Stack direction="row" spacing={1}>
          <Button disabled={page === 0} onClick={() => setPage((value) => value - 1)}>Previous</Button>
          <Typography sx={{ alignSelf: "center" }}>Page {page + 1}</Typography>
          <Button disabled={items.length < 50} onClick={() => setPage((value) => value + 1)}>Next</Button>
          <Button onClick={() => setRefresh((value) => value + 1)}>Refresh</Button>
        </Stack>
        {selected && <Box component="section" aria-label="Review selected report" sx={{ p: 2, border: 1, borderColor: "primary.light", borderRadius: 2, bgcolor: "#F8FAFC" }}>
          <Typography variant="h6">Review report — {formatCandidate(selected.candidateId)}</Typography>
          <Typography sx={{ mt: 0.5 }}><strong>Candidate message:</strong> {selected.description}</Typography>
          <Typography variant="body2" color="text.secondary">Status: {selected.status.replaceAll("_", " ")}</Typography>
          <Typography variant="subtitle2" sx={{ mt: 1.5 }}>Review history (first 100 entries)</Typography>
          {history.map((entry) => <Typography key={entry.id} variant="body2">
            {new Date(entry.occurredAt).toLocaleString()} · {entry.action.replaceAll("_", " ")} · {formatCandidate(entry.actorId)}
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
  </Paper>;
}
