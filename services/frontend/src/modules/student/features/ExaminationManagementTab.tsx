import { useCallback, useEffect, useMemo, useState } from "react";
import {
  Alert,
  Box,
  Button,
  Card,
  CardContent,
  Chip,
  CircularProgress,
  Collapse,
  Divider,
  FormControl,
  InputLabel,
  MenuItem,
  Pagination,
  Select,
  Stack,
  TextField,
  Typography,
} from "@mui/material";
import {
  listCandidateAttempts,
  listCandidateExams,
  type CandidateAttempt,
  type CandidateExam,
  type CandidateExamSchedule,
} from "./examinationApi";
import CandidateExamPaperDialog from "./CandidateExamPaperDialog";
import ExamConsentDialog from "./ExamConsentDialog";
import {
  startMonitoredScreenShare,
  startSecuritySession,
  verifySecuritySession,
} from "./preExamSecurity";
import "./examination-management.css";

type ScheduleState = "upcoming" | "live" | "past" | "unscheduled";
type ExamFilter = "all" | ScheduleState;
const EMPTY_EXAMS: CandidateExam[] = [];

function currentSchedule(schedules: CandidateExamSchedule[], now: number): {
  state: ScheduleState;
  schedule: CandidateExamSchedule | null;
} {
  const ordered = [...schedules].sort((a, b) => Date.parse(a.startTime) - Date.parse(b.startTime));
  const live = ordered.find((schedule) =>
    Date.parse(schedule.startTime) <= now && now < Date.parse(schedule.endTime));
  if (live) return { state: "live", schedule: live };
  const next = ordered.find((schedule) => Date.parse(schedule.startTime) > now);
  if (next) return { state: "upcoming", schedule: next };
  if (ordered.length > 0) return { state: "past", schedule: ordered[ordered.length - 1] };
  return { state: "unscheduled", schedule: null };
}

function classify(exam: CandidateExam, now: number): ScheduleState {
  return currentSchedule(exam.schedules, now).state;
}

function formatDate(value: string, timeZone: string): string {
  return new Intl.DateTimeFormat(undefined, {
    dateStyle: "medium",
    timeStyle: "short",
    timeZone,
  }).format(new Date(value));
}

function statusLabel(status: ScheduleState): string {
  if (status === "live") return "In progress";
  if (status === "upcoming") return "Upcoming";
  if (status === "past") return "Past schedule";
  return "Schedule pending";
}

function messageForExamLoadError(reason: unknown): string {
  const apiError = reason as { status?: number | null; message?: string };
  if (apiError.status === 403) {
    return "Your account cannot access candidate examination records. Please contact your administrator.";
  }
  return apiError.message ?? "Examinations could not be loaded. Check your connection and try again.";
}

export default function ExaminationManagementTab() {
  const [exams, setExams] = useState<CandidateExam[] | null>(null);
  const [attempts, setAttempts] = useState<CandidateAttempt[]>([]);
  const [attemptPage, setAttemptPage] = useState(0);
  const [attemptPages, setAttemptPages] = useState(0);
  const [error, setError] = useState<string | null>(null);
  const [attemptError, setAttemptError] = useState<string | null>(null);
  const [refreshing, setRefreshing] = useState(false);
  const [search, setSearch] = useState("");
  const [filter, setFilter] = useState<ExamFilter>("all");
  const [expandedExam, setExpandedExam] = useState<string | null>(null);
  const [paperExam, setPaperExam] = useState<CandidateExam | null>(null);
  const [consentExam, setConsentExam] = useState<CandidateExam | null>(null);
  const [now, setNow] = useState(() => Date.now());
  const loadedExams = exams ?? EMPTY_EXAMS;
  const loading = (exams === null && error === null) || refreshing;

  const loadExams = useCallback(async () => {
    try {
      setExams(await listCandidateExams());
      setError(null);
    } catch (reason) {
      setError(messageForExamLoadError(reason));
    }
  }, []);

  const loadAttempts = useCallback(async (page = 0) => {
    try {
      const result = await listCandidateAttempts(page);
      setAttempts(result.content);
      setAttemptPages(result.page?.totalPages ?? result.totalPages ?? 0);
      setAttemptPage(page);
      setAttemptError(null);
    } catch (reason) {
      const failure = reason as { message?: string };
      setAttemptError(failure.message ?? "Attempt history could not be loaded.");
    }
  }, []);

  useEffect(() => {
    let active = true;
    void Promise.all([
      listCandidateExams()
        .then((result) => {
          if (active) {
            setExams(result);
            setError(null);
          }
        })
        .catch((reason: unknown) => {
          if (active) setError(messageForExamLoadError(reason));
        }),
      listCandidateAttempts()
        .then((result) => {
          if (active) {
            setAttempts(result.content);
            setAttemptPages(result.page?.totalPages ?? result.totalPages ?? 0);
            setAttemptError(null);
          }
        })
        .catch((reason: unknown) => {
          if (active) {
            const failure = reason as { message?: string };
            setAttemptError(failure.message ?? "Attempt history could not be loaded.");
          }
        }),
    ]);
    return () => {
      active = false;
    };
  }, []);

  const refresh = () => {
    setRefreshing(true);
    setError(null);
    void Promise.all([loadExams(), loadAttempts()]).finally(() => setRefreshing(false));
  };

  useEffect(() => {
    const timer = window.setInterval(() => setNow(Date.now()), 60_000);
    return () => window.clearInterval(timer);
  }, []);

  const visibleExams = useMemo(() => {
    const query = search.trim().toLowerCase();
    return loadedExams.filter((exam) => {
      const state = classify(exam, now);
      const matchesFilter = filter === "all" || filter === state;
      const matchesSearch = !query
        || `${exam.name} ${exam.code} ${exam.type} ${exam.mode}`.toLowerCase().includes(query);
      return matchesFilter && matchesSearch;
    });
  }, [loadedExams, filter, now, search]);

  const counts = useMemo(() => {
    const countFor = (state: ScheduleState) =>
      loadedExams.filter((exam) => classify(exam, now) === state).length;
    return {
      total: loadedExams.length,
      upcoming: countFor("upcoming"),
      live: countFor("live"),
    };
  }, [loadedExams, now]);

  return (
    <Box className="exams-page">
      {!paperExam && !consentExam && (
        <>
      <Box className="exams-hero">
        <Box>
          <Typography className="eyebrow">YOUR LEARNING</Typography>
          <Typography variant="h4" component="h1" className="exams-title">
            Examination management
          </Typography>
          <Typography className="exams-subtitle">
            Review your assigned examinations, dates and instructions in one place.
          </Typography>
        </Box>
        <Button
          variant="contained"
          onClick={refresh}
          disabled={loading}
          className="refresh-button"
        >
          {loading ? <CircularProgress size={18} color="inherit" /> : "Refresh"}
        </Button>
      </Box>

      <Box className="exam-stat-grid">
        <Card className="exam-stat-card">
          <CardContent>
            <Typography className="stat-label">Assigned examinations</Typography>
            <Typography className="stat-value">{counts.total}</Typography>
            <Typography className="stat-caption">Published and assigned to you</Typography>
          </CardContent>
        </Card>
        <Card className="exam-stat-card">
          <CardContent>
            <Typography className="stat-label">Coming up</Typography>
            <Typography className="stat-value">{counts.upcoming}</Typography>
            <Typography className="stat-caption">With a future scheduled session</Typography>
          </CardContent>
        </Card>
        <Card className="exam-stat-card">
          <CardContent>
            <Typography className="stat-label">Happening now</Typography>
            <Typography className="stat-value">{counts.live}</Typography>
            <Typography className="stat-caption">Within its scheduled time window</Typography>
          </CardContent>
        </Card>
      </Box>

      {error && (
        <Alert
          severity="error"
          action={<Button color="inherit" size="small" onClick={refresh}>Try again</Button>}
          sx={{ mb: 2 }}
        >
          {error}
        </Alert>
      )}
      {attemptError && (
        <Alert severity="warning" sx={{ mb: 2 }}>
          {attemptError}
        </Alert>
      )}

      <Box className="exam-list-toolbar">
        <Box>
          <Typography variant="h6" component="h2">Your examinations</Typography>
          <Typography variant="body2" color="text.secondary">
            {visibleExams.length} {visibleExams.length === 1 ? "examination" : "examinations"}
          </Typography>
        </Box>
        <Stack direction={{ xs: "column", sm: "row" }} spacing={1.5} className="exam-filters">
          <TextField
            size="small"
            label="Search examinations"
            value={search}
            onChange={(event) => setSearch(event.target.value)}
            slotProps={{ htmlInput: { "aria-label": "Search examinations" } }}
          />
          <FormControl size="small" className="exam-status-filter">
            <InputLabel id="exam-status-label">Schedule</InputLabel>
            <Select
              labelId="exam-status-label"
              value={filter}
              label="Schedule"
              onChange={(event) => setFilter(event.target.value as ExamFilter)}
            >
              <MenuItem value="all">All schedules</MenuItem>
              <MenuItem value="upcoming">Upcoming</MenuItem>
              <MenuItem value="live">In progress</MenuItem>
              <MenuItem value="past">Past schedule</MenuItem>
              <MenuItem value="unscheduled">Schedule pending</MenuItem>
            </Select>
          </FormControl>
        </Stack>
      </Box>
        </>
      )}

      <ExamConsentDialog
        open={Boolean(consentExam)}
        examId={consentExam?.examId ?? null}
        examName={consentExam?.name ?? ""}
        onDeclined={() => setConsentExam(null)}
        onAccepted={() => {
          const exam = consentExam;
          setConsentExam(null);
          if (!exam) return;
          void (async () => {
            try {
              await startSecuritySession(exam.examId);
              await verifySecuritySession(exam.examId);
              if (exam.webcamRequired && typeof navigator.mediaDevices?.getDisplayMedia === "function") {
                await startMonitoredScreenShare(exam.examId, () => {
                  setAttemptError(
                    "Screen sharing stopped unexpectedly. Your saved answers are preserved — please contact your proctor or resume sharing."
                  );
                });
              }
            } catch {
              // Proceed gracefully when optional pre-exam security APIs are not enforced for this exam
            }
            setPaperExam(exam);
            window.scrollTo({ top: 0, behavior: "smooth" });
          })();
        }}
      />
      {paperExam && (
        <CandidateExamPaperDialog
          examId={paperExam.examId}
          examName={paperExam.name}
          webcamRequired={paperExam.webcamRequired}
          open
          onClose={() => { setPaperExam(null); void loadAttempts(); }}
        />
      )}

      {!consentExam && !paperExam && (<>
      {loading && loadedExams.length === 0 ? (
        <Box className="exam-loading" role="status">
          <CircularProgress />
          <Typography color="text.secondary">Loading your examinations…</Typography>
        </Box>
      ) : !error && visibleExams.length === 0 ? (
        <Card className="exam-empty">
          <CardContent>
            <Typography variant="h6">
              {loadedExams.length === 0 ? "No examinations assigned yet" : "No matching examinations"}
            </Typography>
            <Typography color="text.secondary">
              {loadedExams.length === 0
                ? "When an examination is published and assigned to you, it will appear here."
                : "Try changing the search text or schedule filter."}
            </Typography>
            {(search || filter !== "all") && (
              <Button sx={{ mt: 1 }} onClick={() => { setSearch(""); setFilter("all"); }}>
                Clear filters
              </Button>
            )}
          </CardContent>
        </Card>
      ) : (
        <Stack spacing={1.5}>
          {visibleExams.map((exam) => {
            const { state, schedule } = currentSchedule(exam.schedules, now);
            const expanded = expandedExam === exam.examId;
            return (
              <Card className={`exam-card exam-card--${state}`} key={exam.assignmentId}>
                <CardContent className="exam-card-content">
                  <Box className="exam-card-topline">
                    <Chip
                      size="small"
                      label={statusLabel(state)}
                      color={state === "live" ? "success" : state === "upcoming" ? "primary" : "default"}
                    />
                    <Typography className="exam-code">{exam.code}</Typography>
                  </Box>
                  <Box className="exam-card-main">
                    <Box sx={{ minWidth: 0 }}>
                      <Typography variant="h6" component="h3" className="exam-name">{exam.name}</Typography>
                      <Typography className="exam-description">
                        {exam.description || "No description provided."}
                      </Typography>
                      <Box className="exam-session" aria-label="Session schedule">
                        <Box className="exam-session-icon" aria-hidden="true">
                          <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8"
                            strokeLinecap="round" strokeLinejoin="round">
                            <rect x="3" y="5" width="18" height="16" rx="2" />
                            <path d="M7 3v4M17 3v4M3 10h18" />
                            <path d="M8 14h.01M12 14h.01M16 14h.01M8 17h.01M12 17h.01" />
                          </svg>
                        </Box>
                        <Box className="exam-session-content">
                          <Typography className="exam-session-label">
                            {state === "live" ? "Current session" : state === "upcoming" ? "Next session"
                              : state === "past" ? "Most recent session" : "Session schedule"}
                          </Typography>
                          {schedule ? (
                            <>
                              <Typography className="exam-session-time">
                                {formatDate(schedule.startTime, schedule.timeZone)} –{" "}
                                {formatDate(schedule.endTime, schedule.timeZone)}
                              </Typography>
                              <Typography className="exam-session-meta">
                                {schedule.timeZone}
                                {schedule.lateEntryAllowed ? " · Late entry allowed" : ""}
                                {exam.schedules.length > 1 ? ` · ${exam.schedules.length} sessions in total` : ""}
                              </Typography>
                            </>
                          ) : (
                            <Typography className="exam-session-time">Not scheduled yet</Typography>
                          )}
                        </Box>
                      </Box>
                      <Stack direction="row" spacing={1} useFlexGap sx={{ mt: 1.5, flexWrap: "wrap" }}>
                        <Chip variant="outlined" size="small" label={exam.type.toLowerCase()} />
                        <Chip variant="outlined" size="small" label={exam.mode.toLowerCase()} />
                        <Chip variant="outlined" size="small" label={`${exam.durationMinutes} min`} />
                        <Chip variant="outlined" size="small" label={`${exam.maxAttempts} attempt${exam.maxAttempts === 1 ? "" : "s"}`} />
                        {exam.webcamRequired && <Chip color="warning" variant="outlined" size="small" label="Camera required" />}
                      </Stack>
                    </Box>
                    <Stack direction={{ xs: "column", sm: "row" }} spacing={1} className="exam-card-actions">
                      <Button
                        variant={state === "live" ? "contained" : "outlined"}
                        onClick={() => setConsentExam(exam)}
                        disabled={state !== "live"}
                      >
                        {state === "live" ? "View question paper" : "Paper opens during session"}
                      </Button>
                      <Button
                        variant={expanded ? "outlined" : "text"}
                        onClick={() => setExpandedExam(expanded ? null : exam.examId)}
                        aria-expanded={expanded}
                        aria-controls={`exam-details-${exam.examId}`}
                      >
                        {expanded ? "Hide details" : "View details"}
                      </Button>
                    </Stack>
                  </Box>
                  <Collapse in={expanded} timeout="auto" unmountOnExit>
                    <Box id={`exam-details-${exam.examId}`} className="exam-details">
                      <Divider sx={{ my: 2 }} />
                      <Box className="exam-detail-grid">
                        <Box>
                          <Typography className="detail-label">Passing marks</Typography>
                          <Typography>{exam.passingMarks}</Typography>
                        </Box>
                        <Box>
                          <Typography className="detail-label">Assigned</Typography>
                          <Typography>{formatDate(exam.assignedAt, "UTC")}</Typography>
                        </Box>
                        {exam.schedules.length > 1 && (
                          <Box className="exam-all-sessions">
                            <Typography className="detail-label">All sessions</Typography>
                            <Stack spacing={1}>
                              {exam.schedules.map((schedule) => (
                                <Typography key={`${schedule.startTime}-${schedule.endTime}`}>
                                  {formatDate(schedule.startTime, schedule.timeZone)} –{" "}
                                  {formatDate(schedule.endTime, schedule.timeZone)} · {schedule.timeZone}
                                  {schedule.lateEntryAllowed ? " · Late entry allowed" : ""}
                                </Typography>
                              ))}
                            </Stack>
                            {attemptPages > 1 && <Pagination sx={{ mt: 2 }} count={attemptPages} page={attemptPage + 1}
                              onChange={(_, selected) => void loadAttempts(selected - 1)} />}
                          </Box>
                        )}
                        {exam.instructions && (
                          <Box className="exam-instructions">
                            <Typography className="detail-label">Instructions</Typography>
                            <Typography sx={{ whiteSpace: "pre-wrap" }}>{exam.instructions}</Typography>
                          </Box>
                        )}
                      </Box>
                    </Box>
                  </Collapse>
                </CardContent>
              </Card>
            );
          })}
        </Stack>
      )}
      {attempts.length > 0 && (
        <Box sx={{ mt: 4 }}>
          <Typography variant="h6" component="h2" sx={{ mb: 1.5 }}>Recent attempts and results</Typography>
          <Stack spacing={1}>
            {attempts.map((attempt) => {
              const exam = loadedExams.find((item) => item.examId === attempt.examId);
              return (
                <Card key={attempt.attemptId}>
                  <CardContent sx={{ display: "flex", justifyContent: "space-between", gap: 2 }}>
                    <Box>
                      <Typography variant="subtitle1">{attempt.examName || exam?.name || "Examination"}</Typography>
                      <Typography variant="body2" color="text.secondary">
                        Attempt {attempt.attemptNumber} · {attempt.status.toLowerCase().replace("_", " ")}
                        {attempt.submittedAt ? ` · ${formatDate(attempt.submittedAt, "UTC")}` : ""}
                      </Typography>
                    </Box>
                    <Typography sx={{ fontWeight: 700 }} aria-label="Attempt score and outcome">
                      {attempt.score === null
                        ? attempt.gradingStatus === "PENDING" ? "Grading pending" : "Result not released"
                        : `${attempt.score} / ${attempt.maximumScore}${attempt.outcome ? ` · ${attempt.outcome}` : ""}`}
                    </Typography>
                  </CardContent>
                </Card>
              );
            })}
          </Stack>
        </Box>
      )}
      </>)}
    </Box>
  );
}
