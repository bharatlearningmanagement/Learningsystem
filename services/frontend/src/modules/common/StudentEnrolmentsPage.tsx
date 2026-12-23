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

type StudentEnrolment = {
  id: string;
  studentId: string;
  enrolmentCode: string;
  universityName: string;
  departmentName: string;
  degreeName: string;
  programmeName: string;
  specialisationName: string | null;
  programmeStructureId: string;
  structureVersion: number;
  admissionSessionCode: string;
  admissionDate: string;
  currentAcademicYear: number;
  currentSemesterId: string;
  currentSemesterNumber: number;
  currentSemesterName: string;
  currentPhaseName: string | null;
  expectedCompletionDate: string | null;
  backlogCount: number;
  enrolmentStatus: "ACTIVE" | "COMPLETED" | "SUSPENDED" | "WITHDRAWN" | "ON_HOLD";
  version: number;
};

type Progression = {
  id: string;
  sessionCode: string;
  fromAcademicYear: number | null;
  toAcademicYear: number;
  toSemesterName: string;
  action: string;
  backlogCount: number;
  remarks: string | null;
  occurredAt: string;
};

type University = { id: string; code: string; name: string; status: string };
type Offering = { id: string; universityId: string; universityName: string; programmeName: string; specialisationName: string | null; status: string };
type Structure = { id: string; programmeOfferingId: string; structureVersion: number; totalDurationYears: number; status: string };
type Session = { id: string; universityId: string; sessionCode: string; status: string };
type Semester = { id: string; semesterNumber: number; semesterName: string; academicYearNumber: number };
type PageRes<T> = { content: T[] };

const sectionSx = {
  p: { xs: 2, sm: 3 },
  bgcolor: "background.paper",
  border: 1,
  borderColor: "divider",
  borderRadius: 3,
  boxShadow: "0 4px 18px rgba(30,41,59,.045)",
};

export default function StudentEnrolmentsPage() {
  const [enrolments, setEnrolments] = useState<StudentEnrolment[]>([]);
  const [universities, setUniversities] = useState<University[]>([]);
  const [offerings, setOfferings] = useState<Offering[]>([]);
  const [structures, setStructures] = useState<Structure[]>([]);
  const [sessions, setSessions] = useState<Session[]>([]);
  const [targetSemesters, setTargetSemesters] = useState<Semester[]>([]);

  // Cascading form: University -> Offering -> Structure + Session
  const [studentId, setStudentId] = useState("");
  const [universityId, setUniversityId] = useState("");
  const [offeringId, setOfferingId] = useState("");
  const [structureId, setStructureId] = useState("");
  const [sessionId, setSessionId] = useState("");
  const [admissionDate, setAdmissionDate] = useState(new Date().toISOString().slice(0, 10));

  const [selected, setSelected] = useState<StudentEnrolment | null>(null);
  const [history, setHistory] = useState<Progression[]>([]);
  const [promoteSessionId, setPromoteSessionId] = useState("");
  const [promoteSemesterId, setPromoteSemesterId] = useState("");
  const [promoteBacklogs, setPromoteBacklogs] = useState("0");
  const [promoteRemarks, setPromoteRemarks] = useState("");

  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [success, setSuccess] = useState("");

  const loadAll = useCallback(async () => {
    setLoading(true);
    try {
      const [eRes, uRes, oRes, stRes, sesRes] = await Promise.all([
        api.get<PageRes<StudentEnrolment>>("/v1/academic/enrolments", { params: { page: 0, size: 50 } }),
        api.get<PageRes<University>>("/v1/academic/universities", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Offering>>("/v1/academic/programme-offerings", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Structure>>("/v1/academic/structures", { params: { page: 0, size: 100 } }),
        api.get<PageRes<Session>>("/v1/academic/sessions", { params: { page: 0, size: 100 } }),
      ]);
      setEnrolments(eRes.data.content);
      setUniversities(uRes.data.content);
      setOfferings(oRes.data.content);
      setStructures(stRes.data.content);
      setSessions(sesRes.data.content);
    } catch (reason) {
      setError((reason as ApiError).message || "Enrolments could not be loaded.");
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadAll();
  }, [loadAll]);

  const inspect = async (enr: StudentEnrolment) => {
    setSelected(enr);
    setPromoteBacklogs(String(enr.backlogCount));
    setPromoteSemesterId("");
    setPromoteSessionId("");
    try {
      const [histRes, semRes] = await Promise.all([
        api.get<Progression[]>(`/v1/academic/enrolments/${enr.id}/progression`),
        api.get<Semester[]>(`/v1/academic/structures/${enr.programmeStructureId}/semesters`),
      ]);
      setHistory(histRes.data);
      setTargetSemesters(semRes.data.filter((s) => s.semesterNumber > enr.currentSemesterNumber));
    } catch (reason) {
      setError((reason as ApiError).message || "Progression details could not be loaded.");
    }
  };

  const enrol = async () => {
    if (!studentId.trim() || !universityId || !offeringId || !structureId || !sessionId || !admissionDate) {
      setError("Complete all enrolment fields.");
      return;
    }
    setBusy(true); setError(""); setSuccess("");
    try {
      await api.post("/v1/academic/enrolments", {
        studentId: studentId.trim(),
        universityId,
        programmeOfferingId: offeringId,
        programmeStructureId: structureId,
        admissionSessionId: sessionId,
        admissionDate,
      });
      setStudentId("");
      setSuccess("Student enrolled with auto-generated enrolment ID.");
      await loadAll();
    } catch (reason) {
      setError((reason as ApiError).message || "Could not enrol student.");
    } finally { setBusy(false); }
  };

  const promote = async () => {
    if (!selected || !promoteSessionId || !promoteSemesterId) {
      setError("Select target session and semester.");
      return;
    }
    setBusy(true); setError(""); setSuccess("");
    try {
      const { data } = await api.post<StudentEnrolment>(`/v1/academic/enrolments/${selected.id}/promote`, {
        version: selected.version,
        targetSessionId: promoteSessionId,
        targetSemesterId: promoteSemesterId,
        backlogCount: Number(promoteBacklogs),
        remarks: promoteRemarks.trim() || null,
      });
      setPromoteRemarks("");
      setSuccess(`Promoted ${data.enrolmentCode} to ${data.currentSemesterName}.`);
      await loadAll();
      await inspect(data);
    } catch (reason) {
      setError((reason as ApiError).message || "Could not promote student.");
    } finally { setBusy(false); }
  };

  const filteredOfferings = offerings.filter((o) => o.status === "ACTIVE" && (!universityId || o.universityId === universityId));
  const filteredStructures = structures.filter((s) => s.status === "ACTIVE" && (!offeringId || s.programmeOfferingId === offeringId));
  const filteredSessions = sessions.filter((s) => s.status === "ACTIVE" && (!universityId || s.universityId === universityId));

  return (
    <Container component="main" maxWidth="lg" sx={{ py: { xs: 2.5, sm: 4 } }}>
      <Stack spacing={3}>
        <Box sx={{
          p: { xs: 2.5, sm: 3.5 }, borderRadius: 4, border: "1px solid #D9E6F1",
          background: "linear-gradient(112deg, #E6F0F9, #F2F7FC 58%, #E6F4F1)",
        }}>
          <Typography variant="overline" sx={{ color: "secondary.dark", fontWeight: 700, letterSpacing: ".08em" }}>
            Academic Master Data · Phase 5
          </Typography>
          <Typography variant="h4" component="h1">Student Enrolment & Progression</Typography>
          <Typography color="text.secondary" sx={{ mt: 0.75 }}>
            Enrol students using approved academic master records, auto-generate enrolment IDs, and manage semester promotion.
          </Typography>
        </Box>

        {error && <Alert severity="error" onClose={() => setError("")}>{error}</Alert>}
        {success && <Alert severity="success" onClose={() => setSuccess("")}>{success}</Alert>}

        <Paper sx={sectionSx}>
          <Stack spacing={2}>
            <Typography variant="h6">New student enrolment</Typography>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
              <TextField fullWidth label="Student UUID" value={studentId} onChange={(e) => setStudentId(e.target.value)} />
              <TextField type="date" label="Admission date" slotProps={{ inputLabel: { shrink: true } }}
                value={admissionDate} onChange={(e) => setAdmissionDate(e.target.value)} />
            </Stack>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
              <TextField select fullWidth label="University" value={universityId} onChange={(e) => {
                setUniversityId(e.target.value); setOfferingId(""); setStructureId(""); setSessionId("");
              }}>
                {universities.filter((u) => u.status === "ACTIVE").map((u) => (
                  <MenuItem key={u.id} value={u.id}>{u.name} ({u.code})</MenuItem>
                ))}
              </TextField>
              <TextField select fullWidth label="Programme offering" value={offeringId} disabled={!universityId}
                onChange={(e) => { setOfferingId(e.target.value); setStructureId(""); }}>
                {filteredOfferings.map((o) => (
                  <MenuItem key={o.id} value={o.id}>{o.programmeName}{o.specialisationName ? ` — ${o.specialisationName}` : ""}</MenuItem>
                ))}
              </TextField>
            </Stack>
            <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5}>
              <TextField select fullWidth label="Academic structure" value={structureId} disabled={!offeringId}
                onChange={(e) => setStructureId(e.target.value)}>
                {filteredStructures.map((s) => (
                  <MenuItem key={s.id} value={s.id}>v{s.structureVersion} ({s.totalDurationYears} years)</MenuItem>
                ))}
              </TextField>
              <TextField select fullWidth label="Admission session" value={sessionId} disabled={!universityId}
                onChange={(e) => setSessionId(e.target.value)}>
                {filteredSessions.map((s) => <MenuItem key={s.id} value={s.id}>{s.sessionCode}</MenuItem>)}
              </TextField>
              <Button variant="contained" disabled={busy} onClick={() => void enrol()}>Enrol</Button>
            </Stack>
          </Stack>
        </Paper>

        <Paper sx={sectionSx}>
          <Typography variant="h6" sx={{ mb: 2 }}>Enrolled students</Typography>
          {loading ? <CircularProgress size={28} /> : enrolments.length === 0 ? (
            <Typography color="text.secondary">No academic enrolments yet.</Typography>
          ) : (
            <Stack spacing={1.25}>
              {enrolments.map((enr) => (
                <Box key={enr.id} sx={{
                  p: 1.75, border: 1, borderRadius: 2,
                  borderColor: selected?.id === enr.id ? "primary.main" : "divider",
                }}>
                  <Stack direction={{ xs: "column", sm: "row" }} spacing={1}
                    sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}>
                    <Box>
                      <Stack direction="row" spacing={1} sx={{ alignItems: "center", flexWrap: "wrap" }}>
                        <Typography sx={{ fontWeight: 700 }}>{enr.enrolmentCode}</Typography>
                        <Chip size="small" label={enr.enrolmentStatus}
                          color={enr.enrolmentStatus === "ACTIVE" ? "success" : "default"} />
                        <Chip size="small" label={`Year ${enr.currentAcademicYear} · ${enr.currentSemesterName}`} variant="outlined" />
                        {enr.backlogCount > 0 && <Chip size="small" color="warning" label={`${enr.backlogCount} backlogs`} />}
                      </Stack>
                      <Typography variant="body2" color="text.secondary">
                        {enr.universityName} → {enr.departmentName} → {enr.programmeName}
                        {enr.specialisationName ? ` (${enr.specialisationName})` : ""} · Session {enr.admissionSessionCode}
                      </Typography>
                    </Box>
                    <Button size="small" onClick={() => void inspect(enr)}>Progression</Button>
                  </Stack>
                </Box>
              ))}
            </Stack>
          )}
        </Paper>

        {selected && (
          <Paper sx={sectionSx}>
            <Stack spacing={2}>
              <Typography variant="h6">Progression — {selected.enrolmentCode}</Typography>
              {selected.enrolmentStatus === "ACTIVE" && targetSemesters.length > 0 && (
                <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} sx={{ alignItems: { sm: "center" } }}>
                  <TextField select fullWidth label="Target session" value={promoteSessionId}
                    onChange={(e) => setPromoteSessionId(e.target.value)}>
                    {sessions.filter((s) => s.status === "ACTIVE").map((s) => (
                      <MenuItem key={s.id} value={s.id}>{s.sessionCode}</MenuItem>
                    ))}
                  </TextField>
                  <TextField select fullWidth label="Target semester" value={promoteSemesterId}
                    onChange={(e) => setPromoteSemesterId(e.target.value)}>
                    {targetSemesters.map((s) => (
                      <MenuItem key={s.id} value={s.id}>Year {s.academicYearNumber} · {s.semesterName}</MenuItem>
                    ))}
                  </TextField>
                  <TextField type="number" label="Backlogs" value={promoteBacklogs} sx={{ width: 110 }}
                    slotProps={{ htmlInput: { min: 0 } }} onChange={(e) => setPromoteBacklogs(e.target.value)} />
                  <TextField fullWidth label="Remarks" value={promoteRemarks} onChange={(e) => setPromoteRemarks(e.target.value)} />
                  <Button variant="contained" disabled={busy} onClick={() => void promote()}>Promote</Button>
                </Stack>
              )}
              {history.map((h) => (
                <Box key={h.id} sx={{ p: 1.5, border: 1, borderColor: "divider", borderRadius: 2 }}>
                  <Typography variant="body2">
                    <strong>{h.action}</strong> · {h.sessionCode} → Year {h.toAcademicYear} · {h.toSemesterName}
                    {h.backlogCount > 0 ? ` · ${h.backlogCount} backlogs` : ""}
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
