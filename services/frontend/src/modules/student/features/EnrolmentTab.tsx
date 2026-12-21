import { useCallback, useEffect, useRef, useState } from "react";
import {
  Alert, Box, Button, Chip, CircularProgress, MenuItem, Paper, Stack, TextField, Typography,
} from "@mui/material";
import { api, type ApiError } from "../../../shared/api";

type Institution = { id: string; name: string };
type Course = { id: string; institutionId: string; name: string };
type Application = {
  id: string;
  enrollmentNumber: string;
  institutionId: string;
  courseId: string;
  academicYear: string;
  semester: number;
  status: string;
  rejectionReason: string | null;
  version: number;
};
type Form = { institutionId: string; courseId: string; academicYear: string; semester: string };

const emptyForm = (): Form => ({ institutionId: "", courseId: "", academicYear: "", semester: "" });
const pageSize = 50;

export default function EnrolmentTab() {
  const [applications, setApplications] = useState<Application[]>([]);
  const [institutions, setInstitutions] = useState<Institution[]>([]);
  const [courses, setCourses] = useState<Course[]>([]);
  const [page, setPage] = useState(0);
  const [institutionPage, setInstitutionPage] = useState(0);
  const [coursePage, setCoursePage] = useState(0);
  const [form, setForm] = useState<Form>(emptyForm);
  const [editing, setEditing] = useState<Application | null>(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");
  const loadSequence = useRef(0);

  const load = useCallback(async () => {
    const request = ++loadSequence.current;
    setLoading(true);
    try {
      const { data } = await api.get<Application[]>("/v1/enrollments/me", { params: { page, size: pageSize } });
      if (request === loadSequence.current) setApplications(data);
    } catch (reason) {
      if (request === loadSequence.current) {
        setApplications([]);
        setError((reason as ApiError).message || "Enrolments could not be loaded.");
      }
    } finally {
      if (request === loadSequence.current) setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    void load();
    return () => { loadSequence.current++; };
  }, [load]);
  useEffect(() => {
    let active = true;
    setInstitutions([]);
    api.get<Institution[]>("/v1/enrollment-catalog/institutions", {
      params: { page: institutionPage, size: pageSize },
    }).then(({ data }) => { if (active) setInstitutions(data); })
      .catch((reason: ApiError) => { if (active) setError(reason.message || "Institutions could not be loaded."); });
    return () => { active = false; };
  }, [institutionPage]);
  useEffect(() => {
    let active = true;
    setCourses([]);
    if (!form.institutionId) return () => { active = false; };
    api.get<Course[]>(`/v1/enrollment-catalog/institutions/${form.institutionId}/courses`, {
      params: { page: coursePage, size: pageSize },
    }).then(({ data }) => { if (active) setCourses(data); })
      .catch((reason: ApiError) => { if (active) setError(reason.message || "Courses could not be loaded."); });
    return () => { active = false; };
  }, [form.institutionId, coursePage]);

  const save = async () => {
    if (!form.institutionId || !form.courseId || !/^\d{4}-\d{4}$/.test(form.academicYear)
        || !/^\d+$/.test(form.semester) || Number(form.semester) < 1 || Number(form.semester) > 30) {
      setError("Select an institution and course, enter an academic year as YYYY-YYYY, and a semester from 1 to 30.");
      return;
    }
    setBusy(true); setError(""); setSuccess("");
    try {
      const application = { ...form, semester: Number(form.semester) };
      if (editing) {
        await api.put(`/v1/enrollments/${editing.id}`, { version: editing.version, application });
      } else {
        await api.post("/v1/enrollments", application);
      }
      setEditing(null); setForm(emptyForm()); setCourses([]); setSuccess("Draft saved.");
      if (page === 0) await load(); else setPage(0);
    } catch (reason) {
      setError((reason as ApiError).message || "Enrolment could not be saved.");
    } finally { setBusy(false); }
  };

  const submit = async (item: Application) => {
    if (!window.confirm("Submit this application for review? You cannot edit it unless it is rejected.")) return;
    setBusy(true); setError(""); setSuccess("");
    try {
      await api.post(`/v1/enrollments/${item.id}/submit`, { version: item.version });
      setSuccess("Application submitted for review.");
      await load();
    } catch (reason) {
      setError((reason as ApiError).message || "Application could not be submitted.");
    } finally { setBusy(false); }
  };

  const edit = (item: Application) => {
    setEditing(item);
    setInstitutionPage(0); setCoursePage(0);
    setCourses([]);
    setForm({ institutionId: item.institutionId, courseId: item.courseId,
      academicYear: item.academicYear, semester: String(item.semester) });
    setError(""); setSuccess("");
  };

  return <Stack spacing={3}>
    <Box>
      <Typography variant="h4" component="h1">Enrolment</Typography>
      <Typography color="text.secondary">Create an application and follow its review status.</Typography>
    </Box>
    <Alert severity="warning">
      Document upload and approval are not available yet. Submitting an application does not establish
      examination eligibility; the existing examination start rules have not changed.
    </Alert>
    {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
    {success && <Alert severity="success" onClose={() => setSuccess("")}>{success}</Alert>}
    <Paper component="section" sx={{ p: { xs: 2, sm: 3 } }} aria-labelledby="enrolment-form-heading">
      <Stack spacing={2}>
        <Typography id="enrolment-form-heading" variant="h6">{editing ? "Edit application" : "New application"}</Typography>
        <TextField select label="Institution" value={form.institutionId} required fullWidth
          onChange={(event) => {
            setCoursePage(0); setCourses([]);
            setForm({ ...form, institutionId: event.target.value, courseId: "" });
          }}>
          {form.institutionId && !institutions.some((item) => item.id === form.institutionId) &&
            <MenuItem value={form.institutionId}>Current institution ({form.institutionId})</MenuItem>}
          {institutions.map((item) => <MenuItem key={item.id} value={item.id}>{item.name}</MenuItem>)}
        </TextField>
        <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
          <Button size="small" disabled={institutionPage === 0} onClick={() => setInstitutionPage(institutionPage - 1)}>Previous institutions</Button>
          <Typography variant="body2">Page {institutionPage + 1}</Typography>
          <Button size="small" disabled={institutions.length < pageSize} onClick={() => setInstitutionPage(institutionPage + 1)}>Next institutions</Button>
        </Stack>
        <TextField select label="Course" value={form.courseId} required fullWidth disabled={!form.institutionId}
          onChange={(event) => setForm({ ...form, courseId: event.target.value })}>
          {form.courseId && !courses.some((item) => item.id === form.courseId) &&
            <MenuItem value={form.courseId}>Current course ({form.courseId})</MenuItem>}
          {courses.map((item) => <MenuItem key={item.id} value={item.id}>{item.name}</MenuItem>)}
        </TextField>
        <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
          <Button size="small" disabled={!form.institutionId || coursePage === 0} onClick={() => setCoursePage(coursePage - 1)}>Previous courses</Button>
          <Typography variant="body2">Page {coursePage + 1}</Typography>
          <Button size="small" disabled={!form.institutionId || courses.length < pageSize} onClick={() => setCoursePage(coursePage + 1)}>Next courses</Button>
        </Stack>
        <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
          <TextField label="Academic year" placeholder="2026-2027" required fullWidth value={form.academicYear}
            onChange={(event) => setForm({ ...form, academicYear: event.target.value })} />
          <TextField label="Semester" type="number" required fullWidth value={form.semester}
            slotProps={{ htmlInput: { min: 1, max: 30, step: 1 } }}
            onChange={(event) => setForm({ ...form, semester: event.target.value })} />
        </Stack>
        <Stack direction="row" spacing={1}>
          <Button variant="contained" disabled={busy} onClick={() => void save()}>Save draft</Button>
          {editing && <Button disabled={busy} onClick={() => { setEditing(null); setForm(emptyForm()); setCourses([]); }}>Cancel</Button>}
        </Stack>
      </Stack>
    </Paper>
    <Box component="section" aria-labelledby="enrolment-list-heading">
      <Typography id="enrolment-list-heading" variant="h6" sx={{ mb: 2 }}>My applications</Typography>
      {loading ? <CircularProgress aria-label="Loading enrolments" /> : applications.length === 0
        ? <Typography color="text.secondary">No applications on this page.</Typography>
        : <Stack spacing={1.5}>{applications.map((item) => <Paper key={item.id} sx={{ p: 2 }}>
          <Stack spacing={1}>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={1} sx={{ alignItems: { sm: "center" } }}>
              <Typography sx={{ flexGrow: 1, overflowWrap: "anywhere", fontWeight: 700 }}>{item.enrollmentNumber}</Typography>
              <Chip size="small" label={item.status.replaceAll("_", " ")} />
            </Stack>
            <Typography variant="body2" color="text.secondary">{item.academicYear} · Semester {item.semester}</Typography>
            {item.rejectionReason && <Alert severity="warning">Reason: {item.rejectionReason}</Alert>}
            {(item.status === "DRAFT" || item.status === "REJECTED") &&
              <Stack direction="row" spacing={1}>
                <Button disabled={busy} onClick={() => edit(item)}>Edit</Button>
                {item.status === "DRAFT" && <Button disabled={busy} onClick={() => void submit(item)}>Submit</Button>}
              </Stack>}
          </Stack>
        </Paper>)}</Stack>}
      <Stack direction="row" spacing={1} sx={{ mt: 2, alignItems: "center" }}>
        <Button disabled={loading || page === 0} onClick={() => setPage(page - 1)}>Previous</Button>
        <Typography>Page {page + 1}</Typography>
        <Button disabled={loading || applications.length < pageSize} onClick={() => setPage(page + 1)}>Next</Button>
      </Stack>
    </Box>
  </Stack>;
}
