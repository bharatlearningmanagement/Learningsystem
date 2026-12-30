import { useCallback, useEffect, useMemo, useState } from "react";
import { useNavigate } from "react-router-dom";
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  CircularProgress,
  Paper,
  Stack,
  Step,
  StepLabel,
  Stepper,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../../shared/api";
import {
  listCandidateAttempts,
  listCandidateExams,
  type CandidateAttempt,
  type CandidateExam,
} from "./examinationApi";

type StudentEnrolment = {
  id: string;
  enrolmentCode: string;
  universityName: string;
  departmentName: string;
  degreeName: string;
  programmeName: string;
  specialisationName: string | null;
  programmeStructureId: string;
  structureVersion: number;
  admissionSessionCode: string;
  currentAcademicYear: number;
  currentSemesterId: string;
  currentSemesterName: string;
  currentPhaseName: string | null;
  expectedCompletionDate: string | null;
  backlogCount: number;
  enrolmentStatus: string;
};

type SubjectMapping = { id: string };
type Application = { id: string; status: string };
type PageRes<T> = { content: T[] };

function isExamLive(exam: CandidateExam, nowMs: number): boolean {
  return exam.schedules.some((s) => {
    const start = new Date(s.startTime).getTime();
    const end = new Date(s.endTime).getTime();
    return start <= nowMs && nowMs <= end;
  });
}

function isExamUpcoming(exam: CandidateExam, nowMs: number): boolean {
  return (
    !isExamLive(exam, nowMs) &&
    exam.schedules.some((s) => new Date(s.startTime).getTime() > nowMs)
  );
}

const WORKFLOW_STEPS = [
  "Confirm programme enrolment",
  "Review current semester subjects",
  "Complete pre-exam check",
  "Take & complete examination",
];

export default function StudentHomeTab() {
  const navigate = useNavigate();
  const [exams, setExams] = useState<CandidateExam[]>([]);
  const [attempts, setAttempts] = useState<CandidateAttempt[]>([]);
  const [enrolments, setEnrolments] = useState<StudentEnrolment[]>([]);
  const [applications, setApplications] = useState<Application[]>([]);
  const [subjectCount, setSubjectCount] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  const load = useCallback(async () => {
    setLoading(true);
    setError("");
    try {
      const [examRes, enrRes, appRes, attemptRes] = await Promise.allSettled([
        listCandidateExams(),
        api.get<StudentEnrolment[]>("/v1/academic/enrolments/me"),
        api.get<Application[]>("/v1/enrollments/me", { params: { page: 0, size: 50 } }),
        listCandidateAttempts(0),
      ]);

      if (examRes.status === "fulfilled") setExams(examRes.value);
      if (attemptRes.status === "fulfilled") setAttempts(attemptRes.value.content ?? []);
      const enrList = enrRes.status === "fulfilled" ? enrRes.value.data : [];
      setEnrolments(enrList);
      if (appRes.status === "fulfilled") setApplications(appRes.value.data);

      if (enrList.length > 0) {
        const counts = await Promise.allSettled(
          enrList.map((enr) =>
            api.get<PageRes<SubjectMapping>>("/v1/academic/programme-subject-mappings", {
              params: {
                programmeStructureId: enr.programmeStructureId,
                semesterId: enr.currentSemesterId,
                status: "ACTIVE",
                page: 0,
                size: 100,
              },
            })
          )
        );
        const total = counts.reduce(
          (sum, r) => (r.status === "fulfilled" ? sum + (r.value.data.content?.length ?? 0) : sum),
          0
        );
        setSubjectCount(total);
      } else {
        setSubjectCount(0);
      }

      if (examRes.status === "rejected" && enrRes.status === "rejected") {
        setError(((examRes.reason as ApiError)?.message) || "Dashboard data could not be loaded.");
      }
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void load();
  }, [load]);

  const nowMs = Date.now();
  const liveExams = useMemo(() => exams.filter((e) => isExamLive(e, nowMs)), [exams, nowMs]);
  const upcomingExams = useMemo(() => exams.filter((e) => isExamUpcoming(e, nowMs)), [exams, nowMs]);
  const primaryEnrolment = enrolments.find((e) => e.enrolmentStatus === "ACTIVE") ?? enrolments[0] ?? null;

  const activeStep = !primaryEnrolment
    ? 0
    : subjectCount === 0
      ? 1
      : liveExams.length > 0
        ? 2
        : 3;

  return (
    <Stack spacing={3}>
      <Paper
        sx={{
          py: { xs: 2.5, sm: 3.5 },
          px: { xs: 2.5, sm: 4 },
          borderRadius: 3,
          color: "#fff",
          background: "linear-gradient(135deg, #18181B 0%, #450A0A 55%, #991B1B 100%)",
        }}
      >
        <Stack
          direction={{ xs: "column", md: "row" }}
          spacing={2}
          sx={{ alignItems: { md: "center" }, justifyContent: "space-between" }}
        >
          <Box>
            <Typography
              variant="overline"
              sx={{ color: "#FDE68A", letterSpacing: 1.4, fontWeight: 700 }}
            >
              Student Dashboard
            </Typography>
            <Typography variant="h4" component="h1" sx={{ fontWeight: 800, mt: 0.5 }}>
              {primaryEnrolment ? primaryEnrolment.programmeName : "Welcome to your Student Portal"}
            </Typography>
            <Typography variant="body1" sx={{ color: "rgba(255,255,255,0.88)", mt: 0.75 }}>
              {primaryEnrolment
                ? `${primaryEnrolment.universityName} · ${primaryEnrolment.departmentName} · ${primaryEnrolment.currentSemesterName} (${primaryEnrolment.enrolmentCode})`
                : "View your programme enrolment, semester subjects, and assigned examinations."}
            </Typography>
          </Box>
          <Stack direction="row" spacing={1.25} useFlexGap sx={{ flexWrap: "wrap", flexShrink: 0 }}>
            <Button
              variant="contained"
              color="secondary"
              onClick={() => navigate("/student/examination-management")}
            >
              Open examinations
            </Button>
            <Button
              variant="outlined"
              onClick={() => navigate("/student/enrolment")}
              sx={{ color: "#fff", borderColor: "rgba(255,255,255,0.45)" }}
            >
              Enrolment
            </Button>
          </Stack>
        </Stack>
      </Paper>

      {error && (
        <Alert severity="error" action={<Button color="inherit" size="small" onClick={() => void load()}>Retry</Button>}>
          {error}
        </Alert>
      )}

      {loading ? (
        <Box sx={{ py: 5, display: "flex", justifyContent: "center" }}>
          <CircularProgress aria-label="Loading student dashboard" />
        </Box>
      ) : (
        <>
          <Box
            sx={{
              display: "grid",
              gridTemplateColumns: { xs: "1fr", sm: "repeat(2, 1fr)", md: "repeat(4, 1fr)" },
              gap: 2,
            }}
          >
            <Card variant="outlined" sx={{ borderRadius: 3 }}>
              <CardContent>
                <Typography variant="overline" color="text.secondary">Assigned Exams</Typography>
                <Typography variant="h4" sx={{ fontWeight: 800 }}>{exams.length}</Typography>
                <Typography variant="body2" color="text.secondary">
                  {liveExams.length} happening now · {upcomingExams.length} upcoming
                </Typography>
              </CardContent>
            </Card>
            <Card variant="outlined" sx={{ borderRadius: 3 }}>
              <CardContent>
                <Typography variant="overline" color="text.secondary">Live Now</Typography>
                <Typography variant="h4" sx={{ fontWeight: 800, color: liveExams.length > 0 ? "success.main" : "text.primary" }}>
                  {liveExams.length}
                </Typography>
                <Typography variant="body2" color="text.secondary">Ready to enter or resume</Typography>
              </CardContent>
            </Card>
            <Card variant="outlined" sx={{ borderRadius: 3 }}>
              <CardContent>
                <Typography variant="overline" color="text.secondary">Enrolment Status</Typography>
                <Typography variant="h5" sx={{ fontWeight: 800, mt: 0.5 }}>
                  {primaryEnrolment ? primaryEnrolment.enrolmentStatus : "Pending"}
                </Typography>
                <Typography variant="body2" color="text.secondary">
                  {applications.length} application{applications.length === 1 ? "" : "s"}
                </Typography>
              </CardContent>
            </Card>
            <Card variant="outlined" sx={{ borderRadius: 3 }}>
              <CardContent>
                <Typography variant="overline" color="text.secondary">Semester Subjects</Typography>
                <Typography variant="h4" sx={{ fontWeight: 800 }}>{subjectCount}</Typography>
                <Typography variant="body2" color="text.secondary">
                  {primaryEnrolment ? primaryEnrolment.currentSemesterName : "Not assigned"}
                </Typography>
              </CardContent>
            </Card>
          </Box>

          <Paper variant="outlined" sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3 }}>
            <Typography variant="subtitle1" sx={{ fontWeight: 700, mb: 2 }}>
              Your Student Workflow
            </Typography>
            <Stepper activeStep={activeStep} alternativeLabel>
              {WORKFLOW_STEPS.map((label) => (
                <Step key={label}>
                  <StepLabel>{label}</StepLabel>
                </Step>
              ))}
            </Stepper>
          </Paper>

          <Paper variant="outlined" sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3 }}>
            <Stack
              direction="row"
              spacing={1}
              useFlexGap
              sx={{ alignItems: "center", justifyContent: "space-between", flexWrap: "wrap", mb: 2 }}
            >
              <Typography variant="h6" sx={{ fontWeight: 700 }}>
                Active &amp; Upcoming Examinations
              </Typography>
              <Button size="small" onClick={() => navigate("/student/examination-management")}>
                View all examinations
              </Button>
            </Stack>
            {liveExams.length === 0 && upcomingExams.length === 0 ? (
              <Alert severity="info">
                No examinations are currently open or scheduled. Check Examination management for past schedules.
              </Alert>
            ) : (
              <Stack spacing={1.5}>
                {[...liveExams, ...upcomingExams].slice(0, 4).map((exam) => {
                  const live = isExamLive(exam, nowMs);
                  const schedule = exam.schedules[0];
                  return (
                    <Box
                      key={exam.examId}
                      sx={{
                        p: 2,
                        border: 1,
                        borderColor: live ? "success.light" : "divider",
                        borderRadius: 2.5,
                        bgcolor: live ? "rgba(22, 163, 74, 0.04)" : "background.paper",
                      }}
                    >
                      <Stack
                        direction={{ xs: "column", sm: "row" }}
                        spacing={1.5}
                        sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}
                      >
                        <Box sx={{ minWidth: 0 }}>
                          <Stack direction="row" spacing={1} useFlexGap sx={{ alignItems: "center", flexWrap: "wrap" }}>
                            <Chip
                              size="small"
                              label={live ? "In progress" : "Upcoming"}
                              color={live ? "success" : "primary"}
                            />
                            <Typography variant="caption" color="text.secondary">{exam.code}</Typography>
                          </Stack>
                          <Typography variant="subtitle1" sx={{ fontWeight: 700, mt: 0.5 }}>
                            {exam.name}
                          </Typography>
                          <Typography variant="body2" color="text.secondary">
                            {exam.durationMinutes} min · {exam.maxAttempts} attempt{exam.maxAttempts === 1 ? "" : "s"}
                            {schedule
                              ? ` · ${new Date(schedule.startTime).toLocaleString()} – ${new Date(schedule.endTime).toLocaleString()}`
                              : ""}
                          </Typography>
                        </Box>
                        <Button
                          variant={live ? "contained" : "outlined"}
                          onClick={() => navigate("/student/examination-management")}
                          sx={{ flexShrink: 0 }}
                        >
                          {live ? "Start or resume" : "View details"}
                        </Button>
                      </Stack>
                    </Box>
                  );
                })}
              </Stack>
            )}
          </Paper>

          {attempts.length > 0 && (
            <Paper variant="outlined" sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3 }}>
              <Typography variant="h6" sx={{ fontWeight: 700, mb: 2 }}>
                Recent Attempts &amp; Results
              </Typography>
              <Stack spacing={1.25}>
                {attempts.slice(0, 5).map((att) => (
                  <Box
                    key={att.attemptId}
                    sx={{ p: 1.5, border: 1, borderColor: "divider", borderRadius: 2 }}
                  >
                    <Stack direction={{ xs: "column", sm: "row" }} spacing={1} sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}>
                      <Box>
                        <Typography sx={{ fontWeight: 700 }}>{att.examName}</Typography>
                        <Typography variant="body2" color="text.secondary">
                          Attempt #{att.attemptNumber} · Started {new Date(att.startedAt).toLocaleString()}
                          {att.score !== null ? ` · Score ${att.score}/${att.maximumScore}` : ""}
                        </Typography>
                      </Box>
                      <Stack direction="row" spacing={1}>
                        <Chip
                          size="small"
                          label={att.status.replaceAll("_", " ")}
                          color={att.status === "SUBMITTED" ? "success" : att.status === "IN_PROGRESS" ? "primary" : "default"}
                        />
                        {att.outcome && (
                          <Chip size="small" label={att.outcome} color={att.outcome === "PASS" ? "success" : "error"} variant="outlined" />
                        )}
                      </Stack>
                    </Stack>
                  </Box>
                ))}
              </Stack>
            </Paper>
          )}

          {primaryEnrolment && (
            <Paper variant="outlined" sx={{ py: { xs: 2.5, sm: 3.5 }, px: { xs: 2.5, sm: 4 }, borderRadius: 3 }}>
              <Stack
                direction={{ xs: "column", sm: "row" }}
                spacing={2}
                sx={{ alignItems: { sm: "center" }, justifyContent: "space-between" }}
              >
                <Box>
                  <Stack direction="row" spacing={1} useFlexGap sx={{ alignItems: "center", flexWrap: "wrap" }}>
                    <Typography variant="h6" sx={{ fontWeight: 700 }}>
                      Academic Programme
                    </Typography>
                    <Chip size="small" color="success" label={primaryEnrolment.enrolmentStatus} />
                  </Stack>
                  <Typography variant="body1" sx={{ mt: 0.5, fontWeight: 600 }}>
                    {primaryEnrolment.programmeName}
                    {primaryEnrolment.specialisationName ? ` — ${primaryEnrolment.specialisationName}` : ""}
                  </Typography>
                  <Typography variant="body2" color="text.secondary">
                    {primaryEnrolment.enrolmentCode} · {primaryEnrolment.degreeName} · Session {primaryEnrolment.admissionSessionCode} · Year {primaryEnrolment.currentAcademicYear} · {primaryEnrolment.currentSemesterName}
                  </Typography>
                </Box>
                <Stack direction="row" spacing={1} sx={{ flexShrink: 0 }}>
                  <Button variant="outlined" onClick={() => navigate("/student/subjects")}>
                    My Subjects ({subjectCount})
                  </Button>
                  <Button variant="text" onClick={() => navigate("/student/enrolment")}>
                    View Enrolment
                  </Button>
                </Stack>
              </Stack>
            </Paper>
          )}
        </>
      )}
    </Stack>
  );
}
