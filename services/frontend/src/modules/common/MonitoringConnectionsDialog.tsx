import { useEffect, useState } from "react";
import { Alert, Box, Button, Chip, Paper, Stack, TextField, Typography } from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useUserDirectory } from "../../shared/useUserDirectory";
import PaginationBar, { paginate } from "./PaginationBar";

type Session = {
  id: string; attemptId: string; candidateId: string; lastHeartbeatAt: string;
  connectionStatus: "CONNECTED" | "INTERRUPTED" | "ENDED";
};
type Interruption = { id: string; lastHeartbeatAt: string; reconnectedAt: string };
type AuditEntry = {
  id: string; eventType: string; severity: string; details: string; actorRole: string; occurredAt: string;
};

export default function MonitoringConnectionsDialog({ examId, examName, onClose }: {
  examId: string; examName: string; onClose: () => void;
}) {
  const [sessions, setSessions] = useState<Session[]>([]);
  const { resolveActor } = useUserDirectory();
  const [selected, setSelected] = useState<Session | null>(null);
  const [interruptions, setInterruptions] = useState<Interruption[]>([]);
  const [auditEntries, setAuditEntries] = useState<AuditEntry[]>([]);
  const [page, setPage] = useState(0);
  const [pageSize, setPageSize] = useState(10);
  const [historyPage, setHistoryPage] = useState(0);
  const [actionNote, setActionNote] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [notice, setNotice] = useState("");
  const base = `/v1/exams/${examId}/monitoring/sessions`;

  const loadAudit = () => {
    api.get<AuditEntry[]>(`/v1/exams/${examId}/security/audit`, { params: { limit: 50 } })
      .then(({ data }) => setAuditEntries(data))
      .catch(() => setAuditEntries([]));
  };

  useEffect(() => {
    let active = true;
    let inFlight = false;
    const load = async () => {
      if (inFlight) return;
      inFlight = true;
      try {
        const { data } = await api.get<Session[]>(base, { params: { page: 0, size: 100 } });
        if (active) { setSessions(data); setError(""); }
      } catch (reason) {
        if (active) setError((reason as ApiError).message || "Connection statuses could not be loaded.");
      } finally { inFlight = false; }
    };
    void load();
    loadAudit();
    const timer = window.setInterval(() => void load(), 15_000);
    return () => { active = false; window.clearInterval(timer); };
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [base]);

  useEffect(() => {
    let active = true;
    if (selected) {
      api.get<Interruption[]>(`${base}/${selected.id}/interruptions`, { params: { page: historyPage, size: 50 } })
        .then(({ data }) => { if (active) setInterruptions(data); })
        .catch((reason: ApiError) => { if (active) setError(reason.message || "Connection history could not be loaded."); });
    }
    return () => { active = false; };
  }, [base, selected, historyPage]);

  const runProctorAction = async (
    attemptId: string,
    action: "warn" | "lock" | "unlock" | "terminate"
  ) => {
    const reason = actionNote.trim() || `Proctor ${action} action`;
    setBusy(true);
    setError("");
    setNotice("");
    try {
      if (action === "warn") {
        await api.post(`/v1/exams/attempts/${attemptId}/security/warn`, { message: reason });
        setNotice("Warning issued and recorded in security audit log.");
      } else if (action === "lock") {
        await api.post(`/v1/exams/attempts/${attemptId}/security/lock`, { reason });
        setNotice("Examination attempt locked.");
      } else if (action === "unlock") {
        await api.post(`/v1/exams/attempts/${attemptId}/security/unlock`, { notes: reason });
        setNotice("Reconnection approved; examination attempt unlocked.");
      } else {
        await api.post(`/v1/exams/attempts/${attemptId}/security/terminate`, {
          trigger: "PROCTOR_TERMINATION",
          reason,
        });
        setNotice("Examination attempt terminated. Saved answers were preserved.");
      }
      setActionNote("");
      loadAudit();
    } catch (err) {
      setError((err as ApiError).message || `Could not perform ${action} action.`);
    } finally {
      setBusy(false);
    }
  };

  return (
    <Paper variant="outlined" sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, my: 2, borderRadius: 3 }} aria-labelledby="connections-title">
      <Typography id="connections-title" variant="h6" sx={{ fontWeight: 700, mb: 2 }}>Live Monitoring & Proctor Controls — {examName}</Typography>
      <Stack spacing={2}>
          <Alert severity="info">
            Shows live browser heartbeat sessions and lets authorised proctors issue warnings, lock/unlock attempts, or terminate sessions with full audit history.
          </Alert>
          {error && <Alert severity="error" role="alert" onClose={() => setError("")}>{error}</Alert>}
          {notice && <Alert severity="success" onClose={() => setNotice("")}>{notice}</Alert>}

          <TextField
            size="small"
            fullWidth
            label="Proctor action note / warning / termination reason"
            value={actionNote}
            onChange={(e) => setActionNote(e.target.value)}
            placeholder="e.g., Multiple faces detected / Approved reconnection after network drop"
          />

          {!error && sessions.length === 0 && <Typography color="text.secondary">No active heartbeat sessions for this examination yet.</Typography>}

          {paginate(sessions, page, pageSize).map((session) => (
            <Box key={session.id} sx={{ border: 1, borderColor: "divider", borderRadius: 2, p: 2, bgcolor: "#F8FAFC" }}>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1} sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
                <Box>
                  <Stack direction="row" spacing={1} sx={{ alignItems: "center", mb: 0.5 }}>
                    <Chip
                      size="small"
                      label={session.connectionStatus}
                      color={session.connectionStatus === "CONNECTED" ? "success" : session.connectionStatus === "INTERRUPTED" ? "warning" : "default"}
                    />
                    <Typography variant="caption" color="text.secondary">
                      Last heartbeat: {new Date(session.lastHeartbeatAt).toLocaleString()}
                    </Typography>
                  </Stack>
                  {(() => {
                    const candidate = resolveActor(session.candidateId);
                    return (
                      <Typography variant="body2">
                        Candidate: <strong>{candidate?.name ?? session.candidateId.slice(0, 8)}</strong>
                        {candidate?.email ? ` (${candidate.email})` : ""}
                      </Typography>
                    );
                  })()}
                </Box>
                <Stack direction="row" spacing={0.75} useFlexGap sx={{ flexWrap: "wrap" }}>
                  <Button size="small" variant="outlined" onClick={() => { setSelected(session); setHistoryPage(0); setInterruptions([]); }}>
                    History
                  </Button>
                  <Button size="small" color="warning" variant="outlined" disabled={busy}
                    onClick={() => void runProctorAction(session.attemptId, "warn")}>
                    Warn
                  </Button>
                  <Button size="small" color="warning" variant="contained" disabled={busy}
                    onClick={() => void runProctorAction(session.attemptId, "lock")}>
                    Lock
                  </Button>
                  <Button size="small" color="success" variant="outlined" disabled={busy}
                    onClick={() => void runProctorAction(session.attemptId, "unlock")}>
                    Unlock
                  </Button>
                  <Button size="small" color="error" variant="contained" disabled={busy}
                    onClick={() => void runProctorAction(session.attemptId, "terminate")}>
                    Terminate
                  </Button>
                </Stack>
              </Stack>
            </Box>
          ))}

          {sessions.length > 0 && (
            <PaginationBar
              totalItems={sessions.length}
              page={page}
              pageSize={pageSize}
              onPageChange={setPage}
              onPageSizeChange={setPageSize}
              pageSizeOptions={[5, 10, 20, 50]}
            />
          )}

          {selected && (
            <Box component="section" sx={{ p: 2, border: 1, borderColor: "divider", borderRadius: 2 }}>
              <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                Recorded interruptions for attempt {selected.attemptId}
              </Typography>
              {interruptions.length === 0 ? (
                <Typography variant="body2" color="text.secondary">No interruptions recorded.</Typography>
              ) : interruptions.map((entry) => (
                <Typography key={entry.id} variant="body2">
                  Last heartbeat {new Date(entry.lastHeartbeatAt).toLocaleString()} · Reconnected {new Date(entry.reconnectedAt).toLocaleString()}
                </Typography>
              ))}
              <Stack direction="row" spacing={1} sx={{ mt: 1 }}>
                <Button size="small" disabled={historyPage === 0} onClick={() => setHistoryPage((value) => value - 1)}>Previous</Button>
                <Typography sx={{ alignSelf: "center" }} variant="body2">Page {historyPage + 1}</Typography>
                <Button size="small" disabled={interruptions.length < 50} onClick={() => setHistoryPage((value) => value + 1)}>Next</Button>
              </Stack>
            </Box>
          )}

          {auditEntries.length > 0 && (
            <Box component="section" sx={{ p: 2, border: 1, borderColor: "divider", borderRadius: 2 }}>
              <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 1 }}>
                Recent Security Audit Events ({auditEntries.length})
              </Typography>
              <Stack spacing={0.75}>
                {auditEntries.slice(0, 10).map((entry) => (
                  <Box key={entry.id} sx={{ display: "flex", gap: 1, alignItems: "center", flexWrap: "wrap" }}>
                    <Chip size="small" label={entry.severity}
                      color={entry.severity === "CRITICAL" ? "error" : entry.severity === "HIGH" ? "warning" : "default"} />
                    <Typography variant="body2" sx={{ fontWeight: 600 }}>{entry.eventType}</Typography>
                    <Typography variant="body2" color="text.secondary">{entry.details}</Typography>
                    <Typography variant="caption" color="text.secondary" sx={{ ml: "auto" }}>
                      {new Date(entry.occurredAt).toLocaleString()}
                    </Typography>
                  </Box>
                ))}
              </Stack>
            </Box>
          )}

          <Button onClick={onClose}>Close</Button>
        </Stack>
    </Paper>
  );
}
