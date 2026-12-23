import { useCallback, useEffect, useRef, useState } from "react";
import {
  Alert, Box, Button, Chip, CircularProgress, Container, MenuItem, Paper, Stack, TextField, Typography,
} from "@mui/material";
import { api, type ApiError } from "../../shared/api";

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
    if (action === "reject" && !window.confirm(`Reject ${item.enrollmentNumber}?`)) return;
    if (action === "approve" && !window.confirm(`Approve ${item.enrollmentNumber}?`)) return;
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
      <Paper component="section" sx={{ p: { xs: 2, sm: 3 } }} aria-labelledby="catalog-heading">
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
      <Paper component="section" sx={{ p: { xs: 2, sm: 3 } }} aria-labelledby="pending-heading">
        <Stack spacing={2}>
          <Typography variant="h6" id="pending-heading">Pending applications</Typography>
          <Stack direction={{ xs: "column", sm: "row" }} spacing={1}>
            <TextField fullWidth label="Student UUID" value={studentFilter} onChange={(e) => setStudentFilter(e.target.value)} />
            <TextField fullWidth label="Enrolment number" value={numberFilter} onChange={(e) => setNumberFilter(e.target.value)} />
            <Button onClick={() => {
              setPage(0); setFilters({ studentId: studentFilter.trim(), enrollmentNumber: numberFilter.trim() });
            }}>Search</Button>
          </Stack>
          {loading ? <CircularProgress aria-label="Loading applications" /> : items.length === 0
            ? <Typography color="text.secondary">No pending applications on this page.</Typography>
            : items.map((item) => <Box key={item.id} sx={{ p: 2, border: 1, borderColor: "divider", borderRadius: 2 }}>
              <Stack direction={{ xs: "column", sm: "row" }} spacing={1} sx={{ alignItems: { sm: "center" } }}>
                <Box sx={{ flexGrow: 1, overflowWrap: "anywhere" }}>
                  <Typography sx={{ fontWeight: 700 }}>{item.enrollmentNumber}</Typography>
                  <Typography variant="body2">Student: {item.studentId}</Typography>
                  <Typography variant="body2">Institution: {item.institutionId} · Course: {item.courseId}</Typography>
                  <Typography variant="body2">{item.academicYear} · Semester {item.semester}</Typography>
                </Box>
                <Chip size="small" label={item.status.replaceAll("_", " ")} />
                <Button onClick={() => { setSelected(item); setHistory([]); setHistoryPage(0); setRemarks(""); }}>Inspect</Button>
              </Stack>
            </Box>)}
          <Stack direction="row" sx={{ alignItems: "center", gap: 1 }}>
            <Button disabled={loading || page === 0} onClick={() => setPage(page - 1)}>Previous</Button>
            <Typography>Page {page + 1}</Typography>
            <Button disabled={loading || items.length < pageSize} onClick={() => setPage(page + 1)}>Next</Button>
          </Stack>
        </Stack>
      </Paper>
      {selected && <Paper component="section" sx={{ p: { xs: 2, sm: 3 } }} aria-labelledby="review-heading">
        <Stack spacing={2}>
          <Typography variant="h6" id="review-heading">Review {selected.enrollmentNumber}</Typography>
          <TextField label="Remarks / rejection reason" multiline minRows={2} value={remarks}
            slotProps={{ htmlInput: { maxLength: 2000 } }} onChange={(e) => setRemarks(e.target.value)} />
          <Stack direction="row" sx={{ gap: 1, flexWrap: "wrap" }}>
            {selected.status === "SUBMITTED" && <Button disabled={busy} variant="contained" onClick={() => void review(selected, "review")}>Start review</Button>}
            {(selected.status === "SUBMITTED" || selected.status === "UNDER_REVIEW") && <Button disabled={busy} color="success" variant="contained" onClick={() => void review(selected, "approve")}>Approve</Button>}
            <Button disabled={busy} color="error" onClick={() => void review(selected, "reject")}>Reject</Button>
            <Button disabled={busy} onClick={() => { setSelected(null); setHistory([]); }}>Close</Button>
          </Stack>
          <Typography variant="subtitle1">Action history</Typography>
          {history.length === 0 ? <Typography variant="body2">No history on this page.</Typography>
            : history.map((entry) => <Box key={entry.id} sx={{ overflowWrap: "anywhere" }}>
              <Typography variant="body2">{entry.action} · {new Date(entry.occurredAt).toLocaleString()} · Actor {entry.actorId}</Typography>
              <Typography variant="body2" color="text.secondary">{entry.previousStatus ?? "New"} → {entry.newStatus}{entry.remarks ? ` · ${entry.remarks}` : ""}</Typography>
            </Box>)}
          <Stack direction="row" sx={{ alignItems: "center", gap: 1 }}>
            <Button disabled={historyPage === 0} onClick={() => setHistoryPage(historyPage - 1)}>Previous</Button>
            <Typography>Page {historyPage + 1}</Typography>
            <Button disabled={history.length < pageSize} onClick={() => setHistoryPage(historyPage + 1)}>Next</Button>
          </Stack>
        </Stack>
      </Paper>}
    </Stack>
  </Container>;
}
