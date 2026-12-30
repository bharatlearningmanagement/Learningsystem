import { useCallback, useEffect, useRef, useState } from "react";
import {
  Alert, Autocomplete, Box, Button, Chip, CircularProgress, Container, Divider, LinearProgress, MenuItem, Paper, Stack, TextField, Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";
import { useUserDirectory } from "../../shared/useUserDirectory";

type Institution = { id: string; name: string };
type Application = {
  id: string; studentId: string; enrollmentNumber: string; institutionId: string; courseId: string;
  academicYear: string; semester: number; status: string; version: number;
};
type History = {
  id: string; actorId: string; action: string; previousStatus: string | null; newStatus: string;
  remarks: string | null; occurredAt: string;
};
const pageSize = 50;

export default function EnrolmentManagementPage() {
  const { users: directoryUsers, resolveActor } = useUserDirectory();
  const [institutions, setInstitutions] = useState<Institution[]>([]);
  const [institutionPage, setInstitutionPage] = useState(0);
  const [institutionId, setInstitutionId] = useState("");
  const [institutionName, setInstitutionName] = useState("");
  const [courseName, setCourseName] = useState("");
  const [items, setItems] = useState<Application[]>([]);
  const [page, setPage] = useState(0);
  const [studentFilter, setStudentFilter] = useState("");
  const [numberFilter, setNumberFilter] = useState("");
  const [filters, setFilters] = useState({ studentId: "", enrollmentNumber: "" });
  const [selected, setSelected] = useState<Application | null>(null);
  const [history, setHistory] = useState<History[]>([]);
  const [historyPage, setHistoryPage] = useState(0);
  const [remarks, setRemarks] = useState("");
  const [loading, setLoading] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  const sequence = useRef(0);
  const institutionSequence = useRef(0);

  const load = useCallback(async () => {
    const request = ++sequence.current;
    setLoading(true);
    try {
      const { data } = await api.get<Application[]>("/v1/admin/enrollments/pending", {
        params: { page, size: pageSize, studentId: filters.studentId || undefined,
          enrollmentNumber: filters.enrollmentNumber || undefined },
      });
      if (request === sequence.current) setItems(data);
    } catch (reason) {
      if (request === sequence.current) {
        setItems([]);
        setError((reason as ApiError).message || "Applications could not be loaded.");
      }
    } finally { if (request === sequence.current) setLoading(false); }
  }, [page, filters]);
  const loadInstitutions = useCallback(async () => {
    const request = ++institutionSequence.current;
    try {
      const { data } = await api.get<Institution[]>("/v1/enrollment-catalog/institutions", {
        params: { page: institutionPage, size: pageSize },
      });
      if (request === institutionSequence.current) setInstitutions(data);
    } catch (reason) {
      if (request === institutionSequence.current) {
        setInstitutions([]);
        setError((reason as ApiError).message || "Institutions could not be loaded.");
      }
    }
  }, [institutionPage]);
  useEffect(() => {
    void load();
    return () => { sequence.current++; };
  }, [load]);
  useEffect(() => {
    void loadInstitutions();
    return () => { institutionSequence.current++; };
  }, [loadInstitutions]);
  useEffect(() => {
    let active = true;
    if (!selected) return () => { active = false; };
    api.get<History[]>(`/v1/admin/enrollments/${selected.id}/history`, {
      params: { page: historyPage, size: pageSize },
    }).then(({ data }) => { if (active) setHistory(data); })
      .catch((reason: ApiError) => {
        if (active) {
          setHistory([]);
          setError(reason.message || "History could not be loaded.");
        }
      });
    return () => { active = false; };
  }, [selected, historyPage]);

  const createInstitution = async () => {
    if (!institutionName.trim()) { setError("Enter an institution name."); return; }
    setBusy(true); setError(""); setSuccess("");
    try {
      await api.post("/v1/enrollment-catalog/institutions", { name: institutionName.trim() });
      setInstitutionName(""); setSuccess("Institution created.");
      if (institutionPage === 0) await loadInstitutions(); else setInstitutionPage(0);
    } catch (reason) { setError((reason as ApiError).message || "Institution could not be created."); }
    finally { setBusy(false); }
  };
  const createCourse = async () => {
    if (!institutionId || !courseName.trim()) { setError("Select an institution and enter a course name."); return; }
    setBusy(true); setError(""); setSuccess("");
    try {
      await api.post(`/v1/enrollment-catalog/institutions/${institutionId}/courses`, { name: courseName.trim() });
      setCourseName(""); setSuccess("Course created.");
    } catch (reason) { setError((reason as ApiError).message || "Course could not be created."); }
    finally { setBusy(false); }
  };
  const review = async (item: Application, action: "review" | "approve" | "reject") => {
    if (action === "reject" && !remarks.trim()) { setError("Enter a reason before rejecting an application."); return; }
    setBusy(true); setError(""); setSuccess("");
    try {
      await api.post(`/v1/admin/enrollments/${item.id}/${action}`, {
        version: item.version, remarks: remarks.trim() || null,
      });
      setSelected(null); setHistory([]); setRemarks("");
      setSuccess(action === "review" ? "Application moved to review."
        : action === "approve" ? "Application approved." : "Application rejected.");
      await load();
    } catch (reason) { setError((reason as ApiError).message || "Application could not be updated."); }
    finally { setBusy(false); }
  };
  return <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
    <Stack spacing={3}>
      <Box><Typography variant="h4" component="h1">Enrolment management</Typography>
        <Typography color="text.secondary">Manage the catalogue and review submitted applications.</Typography></Box>
      <Alert severity="warning">Document verification and enrolment approval are not available. Review or submission does not establish eligibility, and examination start rules have not changed.</Alert>
      {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
      {success && <Alert severity="success" onClose={() => setSuccess("")}>{success}</Alert>}
      <Paper component="section" sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3 }} aria-labelledby="catalog-heading">
        <Stack spacing={2}>
          <Typography variant="h6" id="catalog-heading">Institution and course catalogue</Typography>
          <Stack direction={{ xs: "column", sm: "row" }} spacing={1}>
            <TextField fullWidth label="Institution name" value={institutionName}
              slotProps={{ htmlInput: { maxLength: 150 } }} onChange={(e) => setInstitutionName(e.target.value)} />
            <Button disabled={busy} variant="contained" onClick={() => void createInstitution()}>Create institution</Button>
          </Stack>
          <TextField select label="Institution for course" value={institutionId}
            onChange={(e) => setInstitutionId(e.target.value)}>
            {institutionId && !institutions.some((item) => item.id === institutionId) &&
              <MenuItem value={institutionId}>Selected institution ({institutionId})</MenuItem>}
            {institutions.map((item) => <MenuItem key={item.id} value={item.id}>{item.name}</MenuItem>)}
          </TextField>
          <Stack direction="row" sx={{ gap: 1, flexWrap: "wrap", alignItems: "center" }}>
            <Button disabled={institutionPage === 0} onClick={() => setInstitutionPage(institutionPage - 1)}>Previous</Button>
            <Typography>Page {institutionPage + 1}</Typography>
            <Button disabled={institutions.length < pageSize} onClick={() => setInstitutionPage(institutionPage + 1)}>Next</Button>
          </Stack>
          <Stack direction={{ xs: "column", sm: "row" }} spacing={1}>
            <TextField fullWidth label="Course name" value={courseName}
              slotProps={{ htmlInput: { maxLength: 150 } }} onChange={(e) => setCourseName(e.target.value)} />
            <Button disabled={busy} variant="contained" onClick={() => void createCourse()}>Create course</Button>
          </Stack>
        </Stack>
      </Paper>
      <Paper component="section" sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3 }} aria-labelledby="pending-heading">
        <Stack spacing={2}>
          <Typography variant="h6" id="pending-heading">Pending applications</Typography>
          <Stack direction={{ xs: "column", sm: "row" }} spacing={1}>
            <Autocomplete
              freeSolo
              fullWidth
              options={directoryUsers}
              getOptionLabel={(opt) =>
                typeof opt === "string"
                  ? opt
                  : `${opt.fullName || opt.name || opt.email || opt.id}${opt.email ? ` (${opt.email})` : ""}`
              }
              value={directoryUsers.find((u) => u.id === studentFilter) ?? (studentFilter || null)}
              onInputChange={(_, newInput, reason) => {
                if (reason === "input") setStudentFilter(newInput);
                if (reason === "clear") setStudentFilter("");
              }}
              onChange={(_, val) => {
                if (typeof val === "string") setStudentFilter(val.trim());
                else if (val) setStudentFilter(val.id);
                else setStudentFilter("");
              }}
              renderInput={(params) => (
                <TextField {...params} fullWidth label="Student (search name, email, or UUID)" placeholder="All students" />
              )}
            />
            <TextField fullWidth label="Enrolment number" value={numberFilter} onChange={(e) => setNumberFilter(e.target.value)} />
            <Button variant="outlined" sx={{ flexShrink: 0, px: 3 }} onClick={() => {
              setPage(0); setFilters({ studentId: studentFilter.trim(), enrollmentNumber: numberFilter.trim() });
            }}>Search</Button>
          </Stack>
          {loading ? <CircularProgress aria-label="Loading applications" /> : items.length === 0
            ? <Typography color="text.secondary">No pending applications on this page.</Typography>
            : items.map((item) => {
              const student = resolveActor(item.studentId);
              const instName = institutions.find((i) => i.id === item.institutionId)?.name ?? item.institutionId.slice(0, 8);
              return (
                <Box key={item.id} sx={{ p: 2, border: 1, borderColor: selected?.id === item.id ? "primary.main" : "divider", borderRadius: 2.5, bgcolor: selected?.id === item.id ? "#FEF2F2" : "#FFFFFF" }}>
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={1.25} sx={{ alignItems: { sm: "center" } }}>
                    <Box sx={{ flexGrow: 1, minWidth: 0, overflowWrap: "anywhere" }}>
                      <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap", mb: 0.25 }}>
                        <Typography sx={{ fontWeight: 800, fontFamily: "ui-monospace, monospace" }}>{item.enrollmentNumber}</Typography>
                        <Chip size="small" label={item.status.replaceAll("_", " ")} color={item.status === "APPROVED" ? "success" : item.status === "REJECTED" ? "error" : "info"} sx={{ fontWeight: 700, fontSize: "0.68rem" }} />
                      </Stack>
                      <Typography variant="body2" sx={{ fontWeight: 600 }}>
                        {student?.name ?? item.studentId}
                        {student?.email ? ` · ${student.email}` : ""}
                      </Typography>
                      <Typography variant="caption" color="text.secondary">
                        {instName} · {item.academicYear} · Semester {item.semester}
                      </Typography>
                    </Box>
                    <Button variant={selected?.id === item.id ? "contained" : "outlined"} size="small" onClick={() => { setSelected(item); setHistory([]); setHistoryPage(0); setRemarks(""); }}>
                      {selected?.id === item.id ? "Inspecting" : "Inspect"}
                    </Button>
                  </Stack>
                </Box>
              );
            })}
          <Stack direction="row" sx={{ alignItems: "center", gap: 1 }}>
            <Button disabled={loading || page === 0} onClick={() => setPage(page - 1)}>Previous</Button>
            <Typography>Page {page + 1}</Typography>
            <Button disabled={loading || items.length < pageSize} onClick={() => setPage(page + 1)}>Next</Button>
          </Stack>
        </Stack>
      </Paper>
      {selected && (() => {
        const student = resolveActor(selected.studentId);
        const instName = institutions.find((i) => i.id === selected.institutionId)?.name ?? selected.institutionId;
        const stageProgress = selected.status === "APPROVED" ? 100 : selected.status === "UNDER_REVIEW" ? 66 : 33;
        return (
          <Paper component="section" sx={{ p: { xs: 2.5, sm: 3.5 }, borderRadius: 3 }} aria-labelledby="review-heading">
            <Stack spacing={2.5}>
              {/* Executive Review Banner */}
              <Box sx={{ p: { xs: 2, sm: 2.75 }, borderRadius: 3, background: "linear-gradient(135deg, #09090B 0%, #2B0D14 55%, #7F1D1D 100%)", color: "#FFFFFF", boxShadow: "0 12px 28px rgba(24,24,27,0.16)" }}>
                <Stack direction={{ xs: "column", sm: "row" }} spacing={2} sx={{ justifyContent: "space-between", alignItems: { sm: "center" } }}>
                  <Box sx={{ minWidth: 0 }}>
                    <Stack direction="row" spacing={0.75} sx={{ flexWrap: "wrap", mb: 0.75 }}>
                      <Chip size="small" label={selected.enrollmentNumber} sx={{ bgcolor: "rgba(255,255,255,0.16)", color: "#FFFFFF", fontWeight: 800, fontFamily: "ui-monospace, monospace" }} />
                      <Chip size="small" label={selected.status.replaceAll("_", " ")} sx={{ bgcolor: "rgba(244,162,46,0.24)", color: "#FDE68A", fontWeight: 800 }} />
                      <Chip size="small" label={`v${selected.version}`} sx={{ bgcolor: "rgba(255,255,255,0.12)", color: "#FFFFFF", fontWeight: 700 }} />
                    </Stack>
                    <Typography variant="h5" id="review-heading" sx={{ fontWeight: 800, color: "#FFFFFF" }}>
                      {student?.name ?? `Student ${selected.studentId.slice(0, 8)}`}
                    </Typography>
                    <Typography variant="body2" sx={{ color: "rgba(255,255,255,0.82)" }}>
                      {student?.email ? `${student.email} · ` : ""}{instName} · {selected.academicYear} · Semester {selected.semester}
                    </Typography>
                  </Box>
                  <Box sx={{ minWidth: { sm: 168 }, p: 1.5, borderRadius: 2.5, bgcolor: "rgba(0,0,0,0.32)", border: "1px solid rgba(255,255,255,0.14)" }}>
                    <Stack direction="row" sx={{ justifyContent: "space-between", mb: 0.75 }}>
                      <Typography variant="caption" sx={{ color: "rgba(255,255,255,0.75)", fontWeight: 600 }}>Review Progress</Typography>
                      <Typography variant="caption" sx={{ color: "#FDE68A", fontWeight: 800 }}>{stageProgress}%</Typography>
                    </Stack>
                    <LinearProgress variant="determinate" value={stageProgress} sx={{ height: 6, borderRadius: 999, bgcolor: "rgba(255,255,255,0.16)", "& .MuiLinearProgress-bar": { borderRadius: 999, background: "linear-gradient(90deg, #EF2E24 0%, #F4A22E 100%)" } }} />
                  </Box>
                </Stack>
              </Box>

              {/* Structured Metadata Grid */}
              <Box sx={{ display: "grid", gap: 1.5, gridTemplateColumns: { xs: "1fr", sm: "repeat(3, 1fr)" } }}>
                <Box sx={{ p: 1.5, borderRadius: 2, bgcolor: "#FAF8F7", border: 1, borderColor: "divider" }}>
                  <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 700 }}>Student ID</Typography>
                  <Typography variant="body2" sx={{ fontFamily: "ui-monospace, monospace", overflowWrap: "anywhere" }}>{selected.studentId}</Typography>
                </Box>
                <Box sx={{ p: 1.5, borderRadius: 2, bgcolor: "#FAF8F7", border: 1, borderColor: "divider" }}>
                  <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 700 }}>Institution</Typography>
                  <Typography variant="body2" sx={{ fontWeight: 600 }}>{instName}</Typography>
                </Box>
                <Box sx={{ p: 1.5, borderRadius: 2, bgcolor: "#FAF8F7", border: 1, borderColor: "divider" }}>
                  <Typography variant="caption" color="text.secondary" sx={{ fontWeight: 700 }}>Course Reference</Typography>
                  <Typography variant="body2" sx={{ fontFamily: "ui-monospace, monospace", overflowWrap: "anywhere" }}>{selected.courseId}</Typography>
                </Box>
              </Box>

              <TextField label="Remarks / rejection reason" multiline minRows={2} value={remarks}
                slotProps={{ htmlInput: { maxLength: 2000 } }} onChange={(e) => setRemarks(e.target.value)} />
              <Stack direction="row" sx={{ gap: 1, flexWrap: "wrap" }}>
                {selected.status === "SUBMITTED" && <Button disabled={busy} variant="contained" onClick={() => void review(selected, "review")}>Start review</Button>}
                {(selected.status === "SUBMITTED" || selected.status === "UNDER_REVIEW") && <Button disabled={busy} color="success" variant="contained" onClick={() => void review(selected, "approve")}>Approve</Button>}
                <Button disabled={busy} color="error" variant="outlined" onClick={() => void review(selected, "reject")}>Reject</Button>
                <Button disabled={busy} onClick={() => { setSelected(null); setHistory([]); }}>Close</Button>
              </Stack>

              <Divider />
              <Box>
                <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 1.25 }}>Action History ({history.length})</Typography>
                {history.length === 0 ? (
                  <Typography variant="body2" color="text.secondary">No history on this page.</Typography>
                ) : (
                  <Stack spacing={1}>
                    {history.map((entry) => {
                      const actor = resolveActor(entry.actorId);
                      return (
                        <Box key={entry.id} sx={{ p: 1.5, borderRadius: 2, border: 1, borderColor: "divider", bgcolor: "#FCFCFD" }}>
                          <Stack direction={{ xs: "column", sm: "row" }} sx={{ justifyContent: "space-between", gap: 0.5 }}>
                            <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                              <Chip size="small" label={entry.action} sx={{ fontWeight: 700, fontSize: "0.68rem" }} />
                              <Typography variant="body2" sx={{ fontWeight: 700 }}>{actor?.name ?? entry.actorId.slice(0, 8)}</Typography>
                              {actor?.email && <Typography variant="caption" color="text.secondary">({actor.email})</Typography>}
                            </Stack>
                            <Typography variant="caption" color="text.secondary">{new Date(entry.occurredAt).toLocaleString()}</Typography>
                          </Stack>
                          <Typography variant="caption" color="text.secondary" sx={{ display: "block", mt: 0.5 }}>
                            {entry.previousStatus ?? "New"} → <strong>{entry.newStatus}</strong>
                            {entry.remarks ? ` · “${entry.remarks}”` : ""}
                          </Typography>
                        </Box>
                      );
                    })}
                  </Stack>
                )}
              </Box>
              <Stack direction="row" sx={{ alignItems: "center", gap: 1 }}>
                <Button disabled={historyPage === 0} onClick={() => setHistoryPage(historyPage - 1)}>Previous</Button>
                <Typography>Page {historyPage + 1}</Typography>
                <Button disabled={history.length < pageSize} onClick={() => setHistoryPage(historyPage + 1)}>Next</Button>
              </Stack>
            </Stack>
          </Paper>
        );
      })()}
    </Stack>
  </Container>;
}
