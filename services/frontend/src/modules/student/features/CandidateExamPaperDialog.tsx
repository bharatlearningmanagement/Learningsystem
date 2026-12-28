import { useEffect, useRef, useState, type ReactNode } from "react";
import {
  Alert,
  Box,
  Button,
  CircularProgress,
  Divider,
  Paper,
  Stack,
  Radio,
  Checkbox,
  Chip,
  RadioGroup,
  FormControlLabel,
  TextField,
  Typography,
} from "@mui/material";
import { api, type ApiError } from "../../../shared/api";
import "./candidate-exam-paper.css";

type CandidateQuestion = {
  questionVersionId: string;
  sequence: number;
  questionType: string | null;
  content: unknown;
  options: unknown;
  marks: number;
  negativeMarks: number;
};

type CandidatePaper = {
  examId: string;
  snapshotId: string;
  version: number;
  sections: {
    sectionId: string;
    name: string;
    description: string | null;
    sequence: number;
    durationMinutes: number | null;
    negativeMarking: boolean;
    questions: CandidateQuestion[];
  }[];
};

type CandidateAttempt = {
  attemptId: string;
  status: "IN_PROGRESS" | "SUBMITTED" | "EXPIRED";
  gradingStatus: "NOT_STARTED" | "PENDING" | "COMPLETE";
  answers: Record<string, unknown>;
  score: number | null;
  maximumScore: number;
  outcome: "PASS" | "FAIL" | null;
  deadlineAt: string;
};

type Props = {
  examId: string;
  examName: string;
  webcamRequired: boolean;
  open: boolean;
  onClose: () => void;
};

function messageFrom(reason: unknown): string {
  const error = reason as Partial<ApiError>;
  return error.message || "The question paper could not be loaded.";
}

function renderValue(value: unknown, keyPrefix: string): ReactNode {
  if (typeof value === "string" || typeof value === "number") {
    return <Typography component="span" sx={{ whiteSpace: "pre-wrap", overflowWrap: "anywhere" }}>{value}</Typography>;
  }
  if (Array.isArray(value)) {
    return (
      <Stack spacing={0.75}>
        {value.map((item, index) => (
          <Box key={`${keyPrefix}-${index}`}>{renderValue(item, `${keyPrefix}-${index}`)}</Box>
        ))}
      </Stack>
    );
  }
  if (value && typeof value === "object") {
    const entries = Object.entries(value as Record<string, unknown>);
    const displayValue = entries.find(([key]) =>
      ["text", "label", "content", "value", "questiontext", "prompt", "optiontext"]
        .includes(key.toLowerCase()));
    if (displayValue) return renderValue(displayValue[1], `${keyPrefix}-${displayValue[0]}`);
    const visibleEntries = entries.filter(([key]) =>
      !["id", "uuid", "key", "type", "sequence", "order"].includes(key.toLowerCase()));
    return (
      <Stack spacing={0.5}>
        {visibleEntries.map(([key, item]) => (
          <Box key={`${keyPrefix}-${key}`}>{renderValue(item, `${keyPrefix}-${key}`)}</Box>
        ))}
      </Stack>
    );
  }
  return null;
}

function selectedOptions(value: string | undefined): string[] {
  if (!value) return [];
  try {
    const parsed: unknown = JSON.parse(value);
    return Array.isArray(parsed) && parsed.every((item) => typeof item === "string") ? parsed : [];
  } catch {
    return [];
  }
}

export default function CandidateExamPaperDialog({ examId, examName, webcamRequired, open, onClose }: Props) {
  const [paper, setPaper] = useState<CandidatePaper | null>(null);
  const [attempt, setAttempt] = useState<CandidateAttempt | null>(null);
  const [answers, setAnswers] = useState<Record<string, string>>({});
  const [submitting, setSubmitting] = useState(false);
  const pendingAnswerSaves = useRef(new Map<string, Promise<void>>());
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState("");
  const [cameraError, setCameraError] = useState("");
  const [cameraReady, setCameraReady] = useState(false);
  const [cameraLoading, setCameraLoading] = useState(false);
  const [started, setStarted] = useState(false);
  const [issueDescription, setIssueDescription] = useState("");
  const [issueSubmitting, setIssueSubmitting] = useState(false);
  const [issueMessage, setIssueMessage] = useState("");
  const [issueError, setIssueError] = useState("");
  const [heartbeatStatus, setHeartbeatStatus] = useState<
    | { attemptId: string; state: "connected"; receivedAt: string }
    | { attemptId: string; state: "interrupted" }
    | null
  >(null);
  const camera = useRef<MediaStream | null>(null);
  const video = useRef<HTMLVideoElement | null>(null);
  const mounted = useRef(false);
  const attemptRef = useRef<CandidateAttempt | null>(null);

  function reportCameraLoss(attemptId: string) {
    void api.post(`/v1/candidate/exams/attempts/${attemptId}/proctor-events`, {
      eventType: "WEBCAM_UNAVAILABLE", occurredAt: new Date().toISOString(),
      metadata: { deviceState: "disconnected" },
    }).catch(() => {
      if (mounted.current) setCameraError("Camera disconnected and the proctor alert could not be sent. Re-enable it and contact your administrator.");
    });
  }

  useEffect(() => {
    mounted.current = true;
    return () => {
      mounted.current = false;
      camera.current?.getTracks().forEach((track) => track.stop());
      camera.current = null;
    };
  }, []);

  useEffect(() => {
    if (video.current) video.current.srcObject = camera.current;
  }, [cameraReady]);

  const heartbeatAttemptId = attempt?.status === "IN_PROGRESS" ? attempt.attemptId : null;
  useEffect(() => {
    if (!open || !heartbeatAttemptId) return;
    let active = true;
    let inFlight = false;
    const sendHeartbeat = async () => {
      if (inFlight) return;
      inFlight = true;
      try {
        const { data } = await api.post<{ lastHeartbeatAt: string }>(
          `/v1/candidate/exams/attempts/${heartbeatAttemptId}/monitoring/heartbeat`);
        if (active) setHeartbeatStatus({ attemptId: heartbeatAttemptId, state: "connected",
          receivedAt: data.lastHeartbeatAt });
      } catch {
        if (active) setHeartbeatStatus({ attemptId: heartbeatAttemptId, state: "interrupted" });
      } finally {
        inFlight = false;
      }
    };
    void sendHeartbeat();
    const timer = window.setInterval(() => void sendHeartbeat(), 25_000);
    return () => { active = false; window.clearInterval(timer); };
  }, [open, heartbeatAttemptId]);

  async function enableCamera() {
    if (!navigator.mediaDevices?.getUserMedia) {
      setCameraError("Camera access requires a supported browser and a secure connection (HTTPS or localhost).");
      return;
    }
    setCameraLoading(true);
    setCameraError("");
    try {
      const stream = await navigator.mediaDevices.getUserMedia({ video: true, audio: false });
      if (!mounted.current) {
        stream.getTracks().forEach((track) => track.stop());
        return;
      }
      const track = stream.getVideoTracks()[0];
      if (!track || track.readyState !== "live") {
        stream.getTracks().forEach((item) => item.stop());
        throw new Error("The camera is not available. Check your device and try again.");
      }
      camera.current?.getTracks().forEach((item) => item.stop());
      camera.current = stream;
      track.addEventListener("ended", () => {
        if (!mounted.current || camera.current !== stream) return;
        camera.current = null;
        setCameraReady(false);
        setCameraError("Camera disconnected. Re-enable it to continue answering; your exam timer continues.");
        const activeAttempt = attemptRef.current;
        if (activeAttempt?.status === "IN_PROGRESS") {
          reportCameraLoss(activeAttempt.attemptId);
        }
      });
      setCameraReady(true);
    } catch (reason) {
      const failure = reason as { name?: string; message?: string };
      setCameraError(failure.name === "NotAllowedError"
        ? "Camera permission was denied. Allow camera access in your browser and try again."
        : failure.name === "NotFoundError"
          ? "No camera was found. Connect a camera and try again."
          : failure.message || "Camera could not be enabled. Check your browser permissions and device.");
    } finally {
      if (mounted.current) setCameraLoading(false);
    }
  }

  async function startExam() {
    if (loading) return;
    if (webcamRequired && (!camera.current || !cameraReady
      || camera.current.getVideoTracks()[0]?.readyState !== "live")) {
      setCameraError("Enable your camera before starting this examination.");
      return;
    }
    setLoading(true);
    setError("");
    try {
      const { data } = await api.post<CandidateAttempt>(`/v1/candidate/exams/${examId}/attempts`);
      if (!mounted.current) return;
      attemptRef.current = data;
      setAttempt(data);
      setStarted(true);
      if (webcamRequired && data.status === "IN_PROGRESS" && !camera.current) reportCameraLoss(data.attemptId);
      setAnswers(Object.fromEntries(
        Object.entries(data.answers ?? {}).map(([questionId, answer]) => [
          questionId, typeof answer === "string" ? answer : JSON.stringify(answer),
        ]),
      ));
      if (data.status === "IN_PROGRESS") {
        const response = await api.get<CandidatePaper>(`/v1/candidate/exams/${examId}/paper`);
        if (mounted.current) setPaper(response.data);
      } else {
        camera.current?.getTracks().forEach((track) => track.stop());
        camera.current = null;
        setCameraReady(false);
      }
    } catch (reason) {
      if (mounted.current) setError(messageFrom(reason));
    } finally {
      if (mounted.current) setLoading(false);
    }
  }

  async function retryPaper() {
    setLoading(true);
    setError("");
    try {
      const { data } = await api.get<CandidatePaper>(`/v1/candidate/exams/${examId}/paper`);
      if (mounted.current) setPaper(data);
    } catch (reason) {
      if (mounted.current) setError(messageFrom(reason));
    } finally {
      if (mounted.current) setLoading(false);
    }
  }

  async function reportTechnicalIssue() {
    if (!attempt || attempt.status !== "IN_PROGRESS" || issueSubmitting || !issueDescription.trim()) return;
    setIssueSubmitting(true);
    setIssueError("");
    setIssueMessage("");
    try {
      await api.post(`/v1/candidate/exams/attempts/${attempt.attemptId}/incidents`, {
        description: issueDescription.trim(),
      });
      if (mounted.current) {
        setIssueDescription("");
        setIssueMessage("Your technical issue was recorded for administrator review.");
      }
    } catch (reason) {
      if (mounted.current) setIssueError(messageFrom(reason));
    } finally {
      if (mounted.current) setIssueSubmitting(false);
    }
  }

  async function saveAnswer(questionVersionId: string, value: string) {
    if (!attempt || attempt.status !== "IN_PROGRESS" || (webcamRequired && !cameraReady)) return;
    setAnswers((current) => ({ ...current, [questionVersionId]: value }));
    const previous = pendingAnswerSaves.current.get(questionVersionId) ?? Promise.resolve();
    const request = previous.catch(() => undefined).then(async () => {
      const { data } = await api.put<CandidateAttempt>(
        `/v1/candidate/exams/attempts/${attempt.attemptId}/answers/${questionVersionId}`,
        { answer: value },
      );
      setAttempt(data);
      attemptRef.current = data;
    });
    pendingAnswerSaves.current.set(questionVersionId, request);
    try {
      await request;
    } catch (reason) {
      setError(messageFrom(reason));
    } finally {
      if (pendingAnswerSaves.current.get(questionVersionId) === request) {
        pendingAnswerSaves.current.delete(questionVersionId);
      }
    }
  }

  async function submitAttempt() {
    if (!attempt || submitting) return;
    setSubmitting(true);
    setError("");
    try {
      await Promise.all(pendingAnswerSaves.current.values());
      for (const [questionVersionId, answer] of Object.entries(answers)) {
        await api.put(
          `/v1/candidate/exams/attempts/${attempt.attemptId}/answers/${questionVersionId}`,
          { answer },
        );
      }
      const { data } = await api.post<CandidateAttempt>(
        `/v1/candidate/exams/attempts/${attempt.attemptId}/submit`,
      );
      setAttempt(data);
      attemptRef.current = data;
      camera.current?.getTracks().forEach((track) => track.stop());
      camera.current = null;
      setCameraReady(false);
    } catch (reason) {
      setError(messageFrom(reason));
    } finally {
      setSubmitting(false);
    }
  }

  function optionValue(option: unknown): string {
    if (typeof option === "string" || typeof option === "number") return String(option);
    if (option && typeof option === "object") {
      const fields = option as Record<string, unknown>;
      const value = fields.value ?? fields.id ?? fields.optionId ?? fields.code;
      if (typeof value === "string" || typeof value === "number") return String(value);
    }
    return JSON.stringify(option) ?? String(option);
  }

  if (!open) return null;

  return (
    <Paper variant="outlined" className="candidate-exam-dialog" sx={{ my: 2, p: 0, overflow: "hidden" }}
      aria-labelledby="candidate-exam-title">
      <Box className="candidate-exam-header" sx={{ p: 2.5 }}>
        <Typography component="span" className="candidate-exam-eyebrow">Examination workspace</Typography>
        <Typography id="candidate-exam-title" component="h2" className="candidate-exam-title">
          {examName}
        </Typography>
        <Typography component="span" className="candidate-exam-header-caption">
          {started ? "Your question paper" : "Get ready for your examination"}
        </Typography>
      </Box>
      <Box className="candidate-exam-content" sx={{ p: 2.5 }}>
        <Stack spacing={2} className="candidate-exam-content-inner">
          {!started && (
            <Box className="candidate-exam-welcome">
              <Box className="candidate-exam-welcome-icon" aria-hidden="true">
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.8"
                  strokeLinecap="round" strokeLinejoin="round">
                  <path d="M8 3h8l4 4v13a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V4a1 1 0 0 1 1-1h3Z" />
                  <path d="M15 3v5h5M8 12h8M8 16h8" />
                </svg>
              </Box>
              <Box>
                <Typography component="h3" className="candidate-exam-welcome-title">Before you begin</Typography>
                <Typography className="candidate-exam-welcome-text">
                  {webcamRequired
                    ? "Enable your camera and check the preview before starting or resuming your attempt."
                    : "Start when you are ready. The examination timer begins when an attempt starts."}
                </Typography>
                <Typography variant="body2">
                  During an active attempt, this page sends periodic connection heartbeats. They do not transmit video.
                </Typography>
              </Box>
            </Box>
          )}
          {typeof webcamRequired !== "boolean" && (
            <Alert severity="error">Exam camera requirements could not be loaded. Refresh the page or contact your administrator.</Alert>
          )}
          {webcamRequired && (!attempt || attempt.status === "IN_PROGRESS") && (
            <Box className="candidate-camera-card">
              <Box className="candidate-camera-heading">
                <Box>
                  <Typography component="h3" className="candidate-camera-title">Camera check</Typography>
                  <Typography className="candidate-camera-description">
                    Keep your camera enabled throughout the examination.
                  </Typography>
                </Box>
                <Chip size="small" label={cameraReady ? "Camera ready" : "Action required"}
                  color={cameraReady ? "success" : "warning"} variant="outlined" />
              </Box>
              {cameraError && <Alert severity="warning" sx={{ mt: 2 }}>{cameraError}</Alert>}
              <Box className="candidate-camera-layout">
                <Box className="candidate-camera-preview">
                  {cameraReady ? <Box component="video" ref={video} autoPlay muted playsInline
                    aria-label="Your camera preview" /> : (
                    <Box className="candidate-camera-placeholder">
                      <svg aria-hidden="true" viewBox="0 0 24 24" fill="none" stroke="currentColor"
                        strokeWidth="1.6" strokeLinecap="round" strokeLinejoin="round">
                        <path d="M14 7H5a2 2 0 0 0-2 2v7a2 2 0 0 0 2 2h9a2 2 0 0 0 2-2V9a2 2 0 0 0-2-2Z" />
                        <path d="m16 10 5-3v11l-5-3" />
                      </svg>
                      <Typography>Camera preview</Typography>
                    </Box>
                  )}
                </Box>
                <Box className="candidate-camera-instructions">
                  <Typography className="candidate-camera-step">1. Enable your camera</Typography>
                  <Typography variant="body2">Allow camera access when your browser asks.</Typography>
                  <Typography className="candidate-camera-step">2. Check your preview</Typography>
                  <Typography variant="body2">Make sure your camera is working before you continue.</Typography>
                  <Button variant={cameraReady ? "outlined" : "contained"} onClick={() => void enableCamera()}
                    disabled={cameraLoading || cameraReady}>
                    {cameraLoading ? "Enabling camera…" : cameraReady ? "Camera enabled" : "Enable camera"}
                  </Button>
                </Box>
              </Box>
              <Typography className="candidate-camera-privacy">
                Your preview stays on this device. This check does not record or transmit video.
              </Typography>
            </Box>
          )}
          {loading && (
            <Box role="status" sx={{ py: 4, display: "flex", justifyContent: "center" }}>
              <CircularProgress />
            </Box>
          )}
          {error && <Alert severity="error">{error}</Alert>}
          {attempt?.status === "IN_PROGRESS" && (
            <Alert severity={heartbeatStatus?.attemptId === attempt.attemptId && heartbeatStatus.state === "connected" ? "info" : "warning"} role="status">
              {heartbeatStatus?.attemptId !== attempt.attemptId
                ? "Connecting to the heartbeat service. Your exam timer continues."
                : heartbeatStatus.state === "connected"
                  ? `Last connection heartbeat received ${new Date(heartbeatStatus.receivedAt).toLocaleTimeString()}. This does not indicate video monitoring or recording.`
                  : "Connection heartbeat failed. Retrying; your exam timer continues. Contact your administrator if this persists."}
            </Alert>
          )}
          {attempt?.status === "IN_PROGRESS" && (
            <Box component="details" className="candidate-issue-report">
              <Box component="summary" className="candidate-issue-summary">Report a technical issue</Box>
              <Box className="candidate-issue-body">
                <Typography variant="body2" color="text.secondary">
                  Describe the issue without including passwords or other sensitive information. Your exam timer continues.
                </Typography>
                <TextField
                  label="Technical issue"
                  multiline
                  fullWidth
                  minRows={2}
                  value={issueDescription}
                  onChange={(event) => setIssueDescription(event.target.value)}
                  slotProps={{ htmlInput: { maxLength: 2000 } }}
                  disabled={issueSubmitting}
                  sx={{ mt: 1 }}
                />
                {issueError && <Alert severity="error" role="alert" sx={{ mt: 1 }}>{issueError}</Alert>}
                {issueMessage && <Alert severity="success" role="status" sx={{ mt: 1 }}>{issueMessage}</Alert>}
                <Button onClick={() => void reportTechnicalIssue()} sx={{ mt: 1 }}
                  disabled={issueSubmitting || !issueDescription.trim()}>
                  {issueSubmitting ? "Sending…" : "Send issue report"}
                </Button>
              </Box>
            </Box>
          )}
          {started && attempt?.status === "IN_PROGRESS" && !paper && !loading && (
            <Button onClick={() => void retryPaper()}>Retry loading question paper</Button>
          )}
          {started && attempt && !paper && attempt.status !== "IN_PROGRESS" && (
            <Alert severity="info">
              Attempt {attempt.status.toLowerCase().replace("_", " ")}
              {attempt.score === null ? "" : ` · score ${attempt.score}/${attempt.maximumScore}${attempt.outcome ? ` · ${attempt.outcome}` : ""}`}
            </Alert>
          )}
          {paper && (
            <>
              <Typography className="candidate-paper-note">
                Paper version {paper.version} · Answers are saved to your active attempt.
              </Typography>
              {attempt && (
                <Alert severity={attempt.status === "IN_PROGRESS" ? "info" : "success"}>
                  {attempt.status === "IN_PROGRESS"
                    ? `Attempt ${attempt.attemptId.slice(0, 8)} · deadline ${new Date(attempt.deadlineAt).toLocaleString()}`
                    : `Attempt ${attempt.status.toLowerCase().replace("_", " ")}${attempt.score === null ? "" : ` · score ${attempt.score}/${attempt.maximumScore}${attempt.outcome ? ` · ${attempt.outcome}` : ""}`}`}
                </Alert>
              )}
              {paper.sections.map((section) => (
                <Box key={section.sectionId} className="candidate-paper-section">
                  <Box className="candidate-section-heading">
                    <Box>
                      <Typography className="candidate-section-label">Section {section.sequence}</Typography>
                      <Typography variant="h6" component="h3" className="candidate-section-title">{section.name}</Typography>
                    </Box>
                    <Typography className="candidate-section-meta">
                      {section.questions.length} {section.questions.length === 1 ? "question" : "questions"}
                      {section.durationMinutes ? ` · ${section.durationMinutes} min` : ""}
                    </Typography>
                  </Box>
                  {section.description && (
                    <Typography color="text.secondary">{section.description}</Typography>
                  )}
                  <Stack spacing={1.5} sx={{ mt: 1.5 }}>
                    {section.questions.map((question) => (
                      <Box key={question.questionVersionId} className="candidate-question-card">
                        <Stack spacing={1.5}>
                          <Box className="candidate-question-heading">
                            <Typography component="h4" className="candidate-question-title">Question {question.sequence}</Typography>
                            <Typography className="candidate-question-meta">
                              {question.questionType ? `${question.questionType.replaceAll("_", " ")} · ` : ""}
                              {question.marks} {question.marks === 1 ? "mark" : "marks"}
                              {section.negativeMarking && question.negativeMarks > 0
                                ? ` · −${question.negativeMarks} for an incorrect answer` : ""}
                            </Typography>
                          </Box>
                          <Box className="candidate-question-content">{renderValue(question.content, question.questionVersionId)}</Box>
                          {Array.isArray(question.options) && (
                            <>
                              <Divider />
                              <Typography className="candidate-answer-hint">
                                {question.questionType === "MULTIPLE_CHOICE" ? "Select all that apply" : "Select one answer"}
                              </Typography>
                              {question.questionType === "MULTIPLE_CHOICE" ? (
                                <Stack role="group" aria-label={`Options for question ${question.sequence}`}
                                  className="candidate-answer-list">
                                  {question.options.map((option, index) => {
                                    const value = optionValue(option);
                                    const selected = selectedOptions(answers[question.questionVersionId]);
                                    return <FormControlLabel key={`${question.questionVersionId}-option-${index}`}
                                      className={`candidate-answer-option${selected.includes(value) ? " is-selected" : ""}`}
                                      disabled={attempt?.status !== "IN_PROGRESS" || submitting || (webcamRequired && !cameraReady)}
                                      control={<Checkbox checked={selected.includes(value)} onChange={(event) => {
                                        const next = event.target.checked ? [...selected, value] : selected.filter((item) => item !== value);
                                        void saveAnswer(question.questionVersionId, JSON.stringify(next));
                                      }} />}
                                      label={renderValue(option, `${question.questionVersionId}-option-${index}`)} />;
                                  })}
                                </Stack>
                              ) : <RadioGroup
                                aria-label={`Options for question ${question.sequence}`}
                                className="candidate-answer-list"
                                value={answers[question.questionVersionId] ?? ""}
                                onChange={(event) => void saveAnswer(question.questionVersionId, event.target.value)}
                              >
                                {question.options.map((option, index) => (
                                  <FormControlLabel
                                    key={`${question.questionVersionId}-option-${index}`}
                                    className={`candidate-answer-option${answers[question.questionVersionId] === optionValue(option) ? " is-selected" : ""}`}
                                    value={optionValue(option)}
                                    disabled={attempt?.status !== "IN_PROGRESS" || submitting || (webcamRequired && !cameraReady)}
                                    control={<Radio />}
                                    label={
                                      <Box sx={{ display: "flex", gap: 1 }}>
                                        <Typography color="text.secondary">{String.fromCharCode(65 + index)}.</Typography>
                                        <Box>{renderValue(option, `${question.questionVersionId}-option-${index}`)}</Box>
                                      </Box>
                                    }
                                  />
                                ))}
                              </RadioGroup>}
                            </>
                          )}
                          {!Array.isArray(question.options) && (
                            <TextField
                              label="Your answer"
                              multiline
                              minRows={2}
                              fullWidth
                              value={answers[question.questionVersionId] ?? ""}
                              disabled={attempt?.status !== "IN_PROGRESS" || submitting || (webcamRequired && !cameraReady)}
                              onChange={(event) =>
                                setAnswers((current) => ({
                                  ...current,
                                  [question.questionVersionId]: event.target.value,
                                }))
                              }
                              onBlur={(event) => void saveAnswer(question.questionVersionId, event.target.value)}
                            />
                          )}
                        </Stack>
                      </Box>
                    ))}
                    {section.questions.length === 0 && (
                      <Alert severity="warning">No questions are available in this section.</Alert>
                    )}
                  </Stack>
                  <Divider sx={{ mt: 2 }} />
                </Box>
              ))}
            </>
          )}
        </Stack>
      </Box>
      <Box className="candidate-exam-actions" sx={{ p: 2, display: "flex", alignItems: "center", justifyContent: "flex-end", gap: 1.5, borderTop: 1, borderColor: "divider" }}>
        <Typography className="candidate-exam-actions-note">
          {attempt?.status === "IN_PROGRESS" ? "Your exam timer continues if you close this window." : ""}
        </Typography>
        <Button onClick={onClose} variant="outlined">Close</Button>
        {!started && (
          <Button variant="contained" onClick={() => void startExam()}
            disabled={loading || typeof webcamRequired !== "boolean" || (webcamRequired && !cameraReady)}>
            {loading ? "Starting…" : "Start or resume examination"}
          </Button>
        )}
        {attempt?.status === "IN_PROGRESS" && (
          <Button
            variant="contained"
            onClick={() => void submitAttempt()}
            disabled={loading || submitting}
          >
            {submitting ? "Submitting…" : "Submit examination"}
          </Button>
        )}
      </Box>
    </Paper>
  );
}
