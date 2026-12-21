import { useEffect, useState } from "react";
import { Alert, Box, Button, Dialog, DialogContent, DialogTitle, Stack, Typography } from "@mui/material";
import { api, type ApiError } from "../../shared/api";

type Session = {
  id: string; attemptId: string; candidateId: string; lastHeartbeatAt: string;
  connectionStatus: "CONNECTED" | "INTERRUPTED" | "ENDED";
};
type Interruption = { id: string; lastHeartbeatAt: string; reconnectedAt: string };

export default function MonitoringConnectionsDialog({ examId, examName, onClose }: {
  examId: string; examName: string; onClose: () => void;
}) {
  const [sessions, setSessions] = useState<Session[]>([]);
  const [selected, setSelected] = useState<Session | null>(null);
  const [interruptions, setInterruptions] = useState<Interruption[]>([]);
  const [page, setPage] = useState(0);
  const [historyPage, setHistoryPage] = useState(0);
  const [error, setError] = useState("");
  const base = `/v1/exams/${examId}/monitoring/sessions`;

  useEffect(() => {
    let active = true;
    let inFlight = false;
    const load = async () => {
      if (inFlight) return;
      inFlight = true;
      try {
        const { data } = await api.get<Session[]>(base, { params: { page, size: 50 } });
        if (active) { setSessions(data); setError(""); }
      } catch (reason) {
        if (active) setError((reason as ApiError).message || "Connection statuses could not be loaded.");
      } finally { inFlight = false; }
    };
    void load();
    const timer = window.setInterval(() => void load(), 15_000);
    return () => { active = false; window.clearInterval(timer); };
  }, [base, page]);

  useEffect(() => {
    let active = true;
    if (selected) {
      api.get<Interruption[]>(`${base}/${selected.id}/interruptions`, { params: { page: historyPage, size: 50 } })
        .then(({ data }) => { if (active) setInterruptions(data); })
        .catch((reason: ApiError) => { if (active) setError(reason.message || "Connection history could not be loaded."); });
    }
    return () => { active = false; };
  }, [base, selected, historyPage]);

  return <Dialog open onClose={onClose} fullWidth maxWidth="md" aria-labelledby="connections-title">
    <DialogTitle id="connections-title">Connection heartbeats — {examName}</DialogTitle>
    <DialogContent>
      <Stack spacing={2} sx={{ mt: 1 }}>
        <Alert severity="info">
          This shows browser heartbeat activity only. It does not show camera status, prove attendance, or provide video.
          A connection interruption is not evidence of misconduct. Attempts without a heartbeat are not listed.
        </Alert>
        {error && <Alert severity="error" role="alert">{error} Displayed statuses may be stale.</Alert>}
        {!error && sessions.length === 0 && <Typography>No heartbeat sessions on this page.</Typography>}
        {sessions.map((session) => <Box key={session.id} sx={{ border: 1, borderColor: "divider", borderRadius: 2, p: 2 }}>
          <Typography>{session.connectionStatus} · Last received {new Date(session.lastHeartbeatAt).toLocaleString()}</Typography>
          <Typography variant="body2">Candidate {session.candidateId} · Attempt {session.attemptId}</Typography>
          <Button onClick={() => { setSelected(session); setHistoryPage(0); setInterruptions([]); }}>Connection history</Button>
        </Box>)}
        <Stack direction="row" spacing={1}>
          <Button disabled={page === 0} onClick={() => setPage((value) => value - 1)}>Previous</Button>
          <Typography sx={{ alignSelf: "center" }}>Page {page + 1}</Typography>
          <Button disabled={sessions.length < 50} onClick={() => setPage((value) => value + 1)}>Next</Button>
        </Stack>
        {selected && <Box component="section" aria-label="Connection interruption history">
          <Typography variant="h6">Recorded interruptions for {selected.attemptId}</Typography>
          <Typography variant="body2">Gaps are recorded when the candidate reconnects; times bound the gap, not its exact cause or start.</Typography>
          {interruptions.map((entry) => <Typography key={entry.id} variant="body2">
            Last heartbeat {new Date(entry.lastHeartbeatAt).toLocaleString()} · Reconnected {new Date(entry.reconnectedAt).toLocaleString()}
          </Typography>)}
          <Stack direction="row" spacing={1}>
            <Button disabled={historyPage === 0} onClick={() => setHistoryPage((value) => value - 1)}>Previous</Button>
            <Typography sx={{ alignSelf: "center" }}>Page {historyPage + 1}</Typography>
            <Button disabled={interruptions.length < 50} onClick={() => setHistoryPage((value) => value + 1)}>Next</Button>
          </Stack>
        </Box>}
        <Button onClick={onClose}>Close</Button>
      </Stack>
    </DialogContent>
  </Dialog>;
}
