import { useCallback, useEffect, useRef, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Alert,
  Box,
  Button,
  Chip,
  CircularProgress,
  MenuItem,
  Paper,
  Stack,
  Step,
  StepLabel,
  Stepper,
  TextField,
  Typography,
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
type AcademicEnrolment = {
  id: string;
  enrolmentCode: string;
  universityName: string;
  departmentName: string;
  degreeName: string;
  programmeName: string;
  specialisationName: string | null;
  structureVersion: number;
  admissionSessionCode: string;
  currentAcademicYear: number;
  currentSemesterName: string;
  currentPhaseName: string | null;
  expectedCompletionDate: string | null;
  backlogCount: number;
  enrolmentStatus: string;
};
type Form = { institutionId: string; courseId: string; academicYear: string; semester: string };

const emptyForm = (): Form => ({ institutionId: "", courseId: "", academicYear: "2026-2027", semester: "1" });
const pageSize = 50;
const APPLICATION_STEPS = ["Select institution & course", "Save draft application", "Submit for review"];

function statusColor(status: string): "default" | "success" | "warning" | "error" | "primary" {
  switch (status.toUpperCase()) {
    case "APPROVED":
    case "ACTIVE":
      return "success";
    case "SUBMITTED":
    case "PENDING":
    case "UNDER_REVIEW":
      return "primary";
    case "REJECTED":
      return "error";
    case "DRAFT":
      return "warning";
    default:
      return "default";
  }
}

export default function EnrolmentTab() {
  const navigate = useNavigate();
  const [academicEnrolments, setAcademicEnrolments] = useState<AcademicEnrolment[]>([]);
  const [academicLoading, setAcademicLoading] = useState(true);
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

  const loadAcademic = useCallback(async () => {
    setAcademicLoading(true);
    try {
      const { data } = await api.get<AcademicEnrolment[]>("/v1/academic/enrolments/me");
      setAcademicEnrolments(data);
    } catch {
      setAcademicEnrolments([]);
    } finally {
      setAcademicLoading(false);
    }
  }, []);

  const load = useCallback(async () => {
    const request = ++loadSequence.current;
    setLoading(true);
    try {
      const { data } = await api.get<Application[]>("/v1/enrollments/me", { params: { page, size: pageSize } });
      if (request === loadSequence.current) setApplications(data);
    } catch (reason) {
      if (request === loadSequence.current) {
        setApplications([]);
        setError((reason as ApiError).message || "Enrolment applications could not be loaded.");
      }
    } finally {
      if (request === loadSequence.current) setLoading(false);
    }
  }, [page]);

  useEffect(() => {
    void loadAcademic();
  }, [loadAcademic]);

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

  const activeStep = editing
    ? 2
    : form.institutionId && form.courseId
      ? 1
      : 0;

  const institutionName = (id: string) => institutions.find((i) => i.id === id)?.name ?? id;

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
      setEditing(null); setForm(emptyForm()); setCourses([]);
      setSuccess("Application draft saved. You can now submit it for review below.");
      if (page === 0) await load(); else setPage(0);
    } catch (reason) {
      setError((reason as ApiError).message || "Enrolment could not be saved.");
    } finally { setBusy(false); }
  };

  const submit = async (item: Application) => {
    setBusy(true); setError(""); setSuccess("");
    try {
      await api.post(`/v1/enrollments/${item.id}/submit`, { version: item.version });
      setSuccess(`Application ${item.enrollmentNumber} submitted for review.`);
      await load();
    } catch (reason) {
      setError((reason as ApiError).message || "Application could not be submitted.");
    } finally { setBusy(false); }
  };

  const edit = (item: Application) => {
    setEditing(item);
    setInstitutionPage(0); setCoursePage(0);
    setCourses([]);
    setForm({
      institutionId: item.institutionId,
      courseId: item.courseId,
      academicYear: item.academicYear,
      semester: String(item.semester),
    });
    setError(""); setSuccess("");
    window.scrollTo({ top: 0, behavior: "smooth" });
  };

  return (
    <Stack spacing={3}>
      <Paper
        sx={{
          p: { xs: 2.5, sm: 3.5 },
          borderRadius: 3,
          color: "#fff",
          background: "linear-gradient(120deg, #173858, #25577b 65%, #21655f)",
        }}
      >
        <Stack
          direction={{ xs: "column", sm: "row" }}
          spacing={2}
          sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}
        >
          <Box>
            <Typography variant="overline" sx={{ color: "#c8e4ed", letterSpacing: 1.4, fontWeight: 700 }}>
              Student Enrolment
            </Typography>
            <Typography variant="h4" component="h1" sx={{ fontWeight: 800, mt: 0.5 }}>
              Programme Enrolment &amp; Applications
            </Typography>
            <Typography sx={{ color: "#deebf2", mt: 0.5 }}>
              View your active university enrolment and submit new programme enrolment applications.
            </Typography>
          </Box>
          <Stack direction="row" spacing={1} sx={{ flexShrink: 0 }}>
            <Button
              variant="outlined"
              onClick={() => navigate("/student/subjects")}
              sx={{ color: "#fff", borderColor: "rgba(255,255,255,0.45)" }}
            >
              My Subjects
            </Button>
            <Button
              variant="contained"
              color="secondary"
              onClick={() => navigate("/student/examination-management")}
            >
              Examinations
            </Button>
          </Stack>
        </Stack>
      </Paper>

      {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
      {success && <Alert severity="success" onClose={() => setSuccess("")}>{success}</Alert>}

      <Paper variant="outlined" component="section" sx={{ p: { xs: 2, sm: 3 }, borderRadius: 3 }}>
        <Stack spacing={2}>
          <Stack direction="row" spacing={1} useFlexGap sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap" }}>
            <Typography variant="h6" sx={{ fontWeight: 700 }}>Active Academic Enrolment</Typography>
            <Chip size="small" color={academicEnrolments.length > 0 ? "success" : "default"}
              label={academicEnrolments.length > 0 ? `${academicEnrolments.length} Active` : "None assigned"} />
          </Stack>
          {academicLoading ? (
            <CircularProgress size={24} aria-label="Loading active academic enrolment" />
          ) : academicEnrolments.length === 0 ? (
            <Alert severity="info">
              No active academic programme enrolment is linked to your account yet. Submit an application below or contact your university administrator.
            </Alert>
          ) : (
            <Stack spacing={1.5}>
              {academicEnrolments.map((enr) => (
                <Box
                  key={enr.id}
                  sx={{ p: 2, border: 1, borderColor: "success.light", borderRadius: 2.5, bgcolor: "rgba(22, 163, 74, 0.04)" }}
                >
                  <Stack
                    direction={{ xs: "column", sm: "row" }}
                    spacing={1.5}
                    sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}
                  >
                    <Box>
                      <Stack direction="row" spacing={1} useFlexGap sx={{ alignItems: "center", flexWrap: "wrap" }}>
                        <Typography variant="subtitle1" sx={{ fontWeight: 700 }}>
                          {enr.programmeName}{enr.specialisationName ? ` — ${enr.specialisationName}` : ""}
                        </Typography>
                        <Chip size="small" color={statusColor(enr.enrolmentStatus)} label={enr.enrolmentStatus} />
                      </Stack>
                      <Typography variant="body2" color="text.secondary">
                        {enr.enrolmentCode} · {enr.universityName} → {enr.departmentName} · {enr.degreeName}
                      </Typography>
                      <Typography variant="body2" color="text.secondary">
                        Session {enr.admissionSessionCode} · Year {enr.currentAcademicYear} · {enr.currentSemesterName}
                        {enr.currentPhaseName ? ` [${enr.currentPhaseName}]` : ""}
                        {enr.expectedCompletionDate ? ` · Expected completion: ${enr.expectedCompletionDate}` : ""}
                      </Typography>
                    </Box>
                    <Button variant="outlined" size="small" onClick={() => navigate("/student/subjects")} sx={{ flexShrink: 0 }}>
                      View subjects
                    </Button>
                  </Stack>
                </Box>
              ))}
            </Stack>
          )}
        </Stack>
      </Paper>

      <Paper variant="outlined" component="section" sx={{ p: { xs: 2, sm: 3 }, borderRadius: 3 }} aria-labelledby="enrolment-form-heading">
        <Stack spacing={2.5}>
          <Box>
            <Typography id="enrolment-form-heading" variant="h6" sx={{ fontWeight: 700 }}>
              {editing ? `Edit Application — ${editing.enrollmentNumber}` : "New Enrolment Application"}
            </Typography>
            <Typography variant="body2" color="text.secondary">
              Use this form to submit a new enrolment request for another programme or academic term.
            </Typography>
          </Box>
          <Stepper activeStep={activeStep} alternativeLabel>
            {APPLICATION_STEPS.map((label) => (
              <Step key={label}>
                <StepLabel>{label}</StepLabel>
              </Step>
            ))}
          </Stepper>
          <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
            <TextField
              select
              label="Institution"
              value={form.institutionId}
              required
              fullWidth
              onChange={(event) => {
                setCoursePage(0); setCourses([]);
                setForm({ ...form, institutionId: event.target.value, courseId: "" });
              }}
            >
              {form.institutionId && !institutions.some((item) => item.id === form.institutionId) && (
                <MenuItem value={form.institutionId}>Current institution</MenuItem>
              )}
              {institutions.map((item) => <MenuItem key={item.id} value={item.id}>{item.name}</MenuItem>)}
            </TextField>
            <TextField
              select
              label="Course / Programme"
              value={form.courseId}
              required
              fullWidth
              disabled={!form.institutionId}
              onChange={(event) => setForm({ ...form, courseId: event.target.value })}
            >
              {form.courseId && !courses.some((item) => item.id === form.courseId) && (
                <MenuItem value={form.courseId}>Current course</MenuItem>
              )}
              {courses.map((item) => <MenuItem key={item.id} value={item.id}>{item.name}</MenuItem>)}
            </TextField>
          </Stack>
          {(institutionPage > 0 || institutions.length >= pageSize || coursePage > 0 || courses.length >= pageSize) && (
            <Stack direction="row" spacing={2} useFlexGap sx={{ alignItems: "center", flexWrap: "wrap" }}>
              <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                <Button size="small" disabled={institutionPage === 0} onClick={() => setInstitutionPage(institutionPage - 1)}>Prev institutions</Button>
                <Typography variant="caption">Page {institutionPage + 1}</Typography>
                <Button size="small" disabled={institutions.length < pageSize} onClick={() => setInstitutionPage(institutionPage + 1)}>Next institutions</Button>
              </Stack>
              <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
                <Button size="small" disabled={!form.institutionId || coursePage === 0} onClick={() => setCoursePage(coursePage - 1)}>Prev courses</Button>
                <Typography variant="caption">Page {coursePage + 1}</Typography>
                <Button size="small" disabled={!form.institutionId || courses.length < pageSize} onClick={() => setCoursePage(coursePage + 1)}>Next courses</Button>
              </Stack>
            </Stack>
          )}
          <Stack direction={{ xs: "column", sm: "row" }} spacing={2}>
            <TextField
              label="Academic year"
              placeholder="2026-2027"
              required
              fullWidth
              value={form.academicYear}
              onChange={(event) => setForm({ ...form, academicYear: event.target.value })}
            />
            <TextField
              label="Semester"
              type="number"
              required
              fullWidth
              value={form.semester}
              slotProps={{ htmlInput: { min: 1, max: 30, step: 1 } }}
              onChange={(event) => setForm({ ...form, semester: event.target.value })}
            />
          </Stack>
          <Stack direction="row" spacing={1.25}>
            <Button variant="contained" disabled={busy} onClick={() => void save()}>
              {busy ? "Saving…" : editing ? "Update draft" : "Save draft"}
            </Button>
            {editing && (
              <Button disabled={busy} onClick={() => { setEditing(null); setForm(emptyForm()); setCourses([]); }}>
                Cancel edit
              </Button>
            )}
          </Stack>
        </Stack>
      </Paper>

      <Paper variant="outlined" component="section" sx={{ p: { xs: 2, sm: 3 }, borderRadius: 3 }} aria-labelledby="enrolment-list-heading">
        <Stack spacing={2}>
          <Typography id="enrolment-list-heading" variant="h6" sx={{ fontWeight: 700 }}>
            My Enrolment Applications ({applications.length})
          </Typography>
          {loading ? (
            <CircularProgress size={24} aria-label="Loading enrolments" />
          ) : applications.length === 0 ? (
            <Alert severity="info">
              No enrolment applications submitted yet. Your active academic enrolment is shown above.
            </Alert>
          ) : (
            <Stack spacing={1.5}>
              {applications.map((item) => (
                <Paper key={item.id} variant="outlined" sx={{ p: 2, borderRadius: 2.5 }}>
                  <Stack spacing={1}>
                    <Stack direction={{ xs: "column", sm: "row" }} spacing={1} sx={{ alignItems: { sm: "center" } }}>
                      <Typography sx={{ flexGrow: 1, overflowWrap: "anywhere", fontWeight: 700 }}>
                        {item.enrollmentNumber}
                      </Typography>
                      <Chip size="small" color={statusColor(item.status)} label={item.status.replaceAll("_", " ")} />
                    </Stack>
                    <Typography variant="body2" color="text.secondary">
                      {institutionName(item.institutionId)} · {item.academicYear} · Semester {item.semester}
                    </Typography>
                    {item.rejectionReason && <Alert severity="warning">Reason: {item.rejectionReason}</Alert>}
                    {(item.status === "DRAFT" || item.status === "REJECTED") && (
                      <Stack direction="row" spacing={1}>
                        <Button size="small" variant="outlined" disabled={busy} onClick={() => edit(item)}>Edit</Button>
                        {item.status === "DRAFT" && (
                          <Button size="small" variant="contained" disabled={busy} onClick={() => void submit(item)}>
                            Submit for review
                          </Button>
                        )}
                      </Stack>
                    )}
                  </Stack>
                </Paper>
              ))}
            </Stack>
          )}
          {(page > 0 || applications.length >= pageSize) && (
            <Stack direction="row" spacing={1} sx={{ alignItems: "center" }}>
              <Button size="small" disabled={loading || page === 0} onClick={() => setPage(page - 1)}>Previous</Button>
              <Typography variant="body2">Page {page + 1}</Typography>
              <Button size="small" disabled={loading || applications.length < pageSize} onClick={() => setPage(page + 1)}>Next</Button>
            </Stack>
          )}
        </Stack>
      </Paper>
    </Stack>
  );
}
